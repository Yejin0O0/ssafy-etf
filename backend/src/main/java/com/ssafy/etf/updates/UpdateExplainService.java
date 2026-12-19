package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchStatus;

/**
 * 소식 해설을 만들고 검사해 저장한다 (UPD-06, data-pipeline.md '해설 ({@code UPDATE_EXPLAIN})', ADR 0038).
 * <ul>
 *   <li>수집하고 24시간이 지나도 {@code COLLECTED}인 소식은 먼저 {@code FALLBACK}으로 바꾼다.</li>
 *   <li>{@code COLLECTED} 소식을 발표일이 늦은 순으로 한 번씩 시도한다. 시도는 생성 1번과 검사용 LLM 1번이다.</li>
 *   <li>원문 발췌가 없는 소식은 LLM을 부르지 않고 {@code FALLBACK}이다.</li>
 *   <li>규칙 검사(1~5)나 검사용 LLM(6)에 걸리면 시도 횟수를 올리고 검사 이름을 남긴다. 3번 실패하면 {@code FALLBACK}이다.</li>
 *   <li>GMS를 부를 수 없거나 하루 호출 한도가 모자라면 시도로 세지 않고 남은 소식을 다음 실행으로 미룬다.</li>
 *   <li>로그에는 소식 ID와 검사 이름만 남긴다. 원문 발췌·해설·프롬프트는 남기지 않는다.</li>
 * </ul>
 */
@Service
public class UpdateExplainService {

	static final int MAX_ATTEMPTS = 3;
	static final Duration EXPLAIN_DEADLINE = Duration.ofHours(24);
	/** 시도 한 번의 호출 수: 생성과 검사용 LLM */
	static final int CALLS_PER_ATTEMPT = 2;

	private static final Logger log = LoggerFactory.getLogger(UpdateExplainService.class);
	private static final List<UpdateCheck> ALL_CHECKS = List.of(UpdateCheck.SCHEMA, UpdateCheck.EVIDENCE,
		UpdateCheck.NUMBER, UpdateCheck.FORBIDDEN, UpdateCheck.LANGUAGE, UpdateCheck.REVIEW);

	private final UpdateExplanationMapper mapper;
	private final UpdateExplanationStore store;
	private final UpdateExplainer explainer;
	private final UpdateExplanationChecker checker;
	private final UpdateExplanationRules rules;
	private final UpdateExplainCallCounter counter;
	private final String model;
	private final Clock clock;

	public UpdateExplainService(UpdateExplanationMapper mapper, UpdateExplanationStore store,
		UpdateExplainer explainer, UpdateExplanationChecker checker, UpdateExplanationRules rules,
		UpdateExplainCallCounter counter, UpdateExplainProperties properties, Clock clock) {
		this.mapper = mapper;
		this.store = store;
		this.explainer = explainer;
		this.checker = checker;
		this.rules = rules;
		this.counter = counter;
		this.model = properties.model();
		this.clock = clock;
	}

	/** 수집 뒤 실행: {@code COLLECTED} 소식을 해설한다 */
	public BatchResult explainCollected() {
		int expired = mapper.expireCollected(now().minus(EXPLAIN_DEADLINE), now());
		if (expired > 0) {
			log.info("수집 24시간이 지나 기본 문구로 둔 소식: count={}", expired);
		}
		List<UpdateExplainTarget> targets = mapper.findCollected();
		Tally tally = new Tally();
		int deferred = 0;
		UpdateExplainerUnavailableException unavailable = null;
		for (int index = 0; index < targets.size(); index++) {
			UpdateExplainTarget target = targets.get(index);
			if (!hasSourceText(target)) {
				mapper.markFallback(target.id(), UpdateCheck.NO_SOURCE_TEXT.name(), now());
				log.info("원문 발췌가 없어 기본 문구로 둔다: updateId={}", target.id());
				tally.noSourceText++;
				continue;
			}
			if (deferred > 0 || !counter.hasRoom(CALLS_PER_ATTEMPT)) {
				// 한도에 닿거나 GMS를 부를 수 없어도, 원문 발췌가 없는 소식은 LLM 없이 처리하도록 끝까지 돈다
				deferred++;
				continue;
			}
			Attempt attempt;
			try {
				attempt = attempt(target);
			} catch (UpdateExplainerUnavailableException e) {
				unavailable = e;
				deferred++;
				continue;
			}
			if (attempt.passed()) {
				tally.explained++;
			} else {
				boolean fallback = target.attemptCount() + 1 >= MAX_ATTEMPTS;
				mapper.recordFailure(target.id(), attempt.failedCheck().name(), fallback, now());
				tally.failed++;
			}
		}
		if (unavailable != null) {
			return unavailable(unavailable, targets.size(), tally.explained, tally.failed + tally.noSourceText,
				deferred);
		}
		if (deferred > 0) {
			log.info("하루 해설 호출 한도에 닿아 남은 소식을 미룬다: deferred={}", deferred);
		}
		return BatchResult.success(targets.size(), tally.explained, tally.failed + tally.noSourceText);
	}

	/**
	 * 수동 다시 만들기: 대상마다 시도 횟수를 0부터 세어 이 실행에서 최대 3번 시도한다.
	 * 3번 실패해도 상태와 옛 해설은 그대로 두고 시도 횟수와 검사 이름만 남긴다. 대상은 마지막으로 바뀐 때가 이른 것부터라,
	 * 실패한 대상은 뒤로 가고 다음 요청은 아직 시도하지 않은 대상부터 만든다.
	 */
	public BatchResult regenerate(UpdateRegeneration regeneration) {
		List<UpdateExplainTarget> targets = mapper.findRegenerationTargets(regeneration, rules.promptVersion());
		Tally tally = new Tally();
		for (int index = 0; index < targets.size(); index++) {
			UpdateExplainTarget target = targets.get(index);
			if (!hasSourceText(target)) {
				log.info("원문 발췌가 없어 다시 만들지 않는다: updateId={}", target.id());
				continue;
			}
			for (int attempts = 0; attempts < MAX_ATTEMPTS; attempts++) {
				if (!counter.hasRoom(CALLS_PER_ATTEMPT)) {
					log.info("하루 해설 호출 한도에 닿아 다시 만들기를 멈춘다: deferred={}", targets.size() - index);
					return BatchResult.success(targets.size(), tally.explained, tally.failed);
				}
				Attempt attempt;
				try {
					attempt = attempt(target);
				} catch (UpdateExplainerUnavailableException e) {
					return unavailable(e, targets.size(), tally.explained, tally.failed, targets.size() - index);
				}
				// 시도 횟수는 첫 시도가 끝난 뒤에 0부터 다시 센다. 한도·GMS 오류로 시도하지 못하면 옛 실패 기록이 남는다
				if (attempt.passed()) {
					if (attempts == 0) {
						mapper.resetAttempts(target.id(), now());
					}
					tally.explained++;
					break;
				}
				if (attempts == 0) {
					store.restartFailures(target.id(), attempt.failedCheck(), now());
				} else {
					mapper.recordFailure(target.id(), attempt.failedCheck().name(), false, now());
				}
				if (attempts + 1 == MAX_ATTEMPTS) {
					tally.failed++;
				}
			}
		}
		return BatchResult.success(targets.size(), tally.explained, tally.failed);
	}

	/** 한 번 시도한다. 통과하면 저장까지 한다 */
	private Attempt attempt(UpdateExplainTarget target) {
		try {
			return tryOnce(target);
		} catch (UpdateExplainerRejectedException e) {
			// 거절도 GMS로 나간 요청이라 하루 호출 수에 센다
			counter.record();
			return failedAttempt(target, UpdateCheck.REJECTED);
		}
	}

	private Attempt tryOnce(UpdateExplainTarget target) {
		String response = explainer.explain(SourceTablePreprocessor.toLlmInput(target.sourceText()), rules);
		counter.record();
		UpdateExplanationChecker.CheckOutcome outcome = checker.check(response, target.sourceText());
		if (outcome instanceof UpdateExplanationChecker.CheckOutcome.Failed failed) {
			return failedAttempt(target, failed.check());
		}
		UpdateExplanationChecker.CheckOutcome.Passed passed = (UpdateExplanationChecker.CheckOutcome.Passed)outcome;
		UpdateExplainer.ReviewVerdict verdict = explainer.review(passed.explanation(), rules);
		counter.record();
		if (!verdict.passed()) {
			return failedAttempt(target, UpdateCheck.REVIEW);
		}
		store.saveExplained(target.id(), passed.explanation(), model, rules.promptVersion(),
			new UpdateExplanationStore.CheckResult(ALL_CHECKS, passed.droppedItemCount()), now());
		log.info("소식 해설을 저장했다: updateId={}, droppedItems={}", target.id(), passed.droppedItemCount());
		return new Attempt(null);
	}

	private static Attempt failedAttempt(UpdateExplainTarget target, UpdateCheck check) {
		log.info("소식 해설 검사 실패: updateId={}, check={}", target.id(), check);
		return new Attempt(check);
	}

	/** 실패로 기록하되 그 전까지 처리한 건수는 남긴다 */
	private BatchResult unavailable(UpdateExplainerUnavailableException failure, int total, int explained, int failed,
		int deferred) {
		log.warn("해설 LLM을 부를 수 없어 남은 소식을 미룬다: deferred={}, reason={}", deferred, failure.getMessage());
		return new BatchResult(BatchStatus.FAILED, total, explained, failed, failure.errorType(),
			"해설 LLM 호출 불가: " + failure.getMessage() + ", 미룬 소식 " + deferred + "건");
	}

	private static boolean hasSourceText(UpdateExplainTarget target) {
		return target.sourceText() != null && !target.sourceText().isBlank();
	}

	private LocalDateTime now() {
		return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
	}

	/** @param failedCheck 통과하면 {@code null} */
	private record Attempt(UpdateCheck failedCheck) {

		boolean passed() {
			return failedCheck == null;
		}
	}

	private static final class Tally {
		private int explained;
		private int failed;
		private int noSourceText;
	}
}
