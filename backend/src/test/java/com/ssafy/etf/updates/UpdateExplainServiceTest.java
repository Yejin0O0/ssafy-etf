package com.ssafy.etf.updates;

import static com.ssafy.etf.updates.UpdateExplanationCheckerTest.*;
import static org.assertj.core.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchStatus;
import com.ssafy.etf.updates.FakeUpdateExplanationMapper.Row;

/**
 * 소식 해설 배치 흐름 (UPD-06, data-pipeline.md '해설 ({@code UPDATE_EXPLAIN})', Issue #348). LLM은 가짜 응답으로 대신하고 원문은
 * 가짜 값이다.
 */
@ExtendWith(OutputCaptureExtension.class)
class UpdateExplainServiceTest {

	private static final Instant NOW = Instant.parse("2097-01-05T01:00:00Z");
	private static final LocalDateTime NOW_UTC = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);
	private static final LocalDate DAY = LocalDate.of(2097, 1, 5);
	private static final String VALID = json("증자 방식이 정해졌어요.",
		item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"));
	private static final String EVIDENCE_MISMATCH = json("공장을 지어요.", item("회사가 공장을 지어요.", "회사는 공장을 건설한다."));
	private static final String NUMBER_MISMATCH = json("보통주를 발행해요.",
		item("보통주 2,760,691주를 발행해요.", "보통주식 (주): -"));
	private static final String FORBIDDEN = json("실적이 좋아질 것으로 기대돼요.",
		item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"));
	private static final String ENGLISH = json("Acme Corp가 매출을 발표했어요.", item(
		"Acme Corp reported revenue of $15.3 billion.",
		"Acme Corp reported revenue of $15.3 billion for the third quarter."));
	private static final String SCHEMA_ERROR = "{\"summary\":\"요약\"}";

	private final FakeUpdateExplanationMapper mapper = new FakeUpdateExplanationMapper();
	private final FakeUpdateExplainer explainer = new FakeUpdateExplainer();

	private UpdateExplainService service(int dailyCallLimit, String promptVersion) {
		Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
		UpdateExplainProperties properties = new UpdateExplainProperties(true, "test-model", promptVersion,
			dailyCallLimit);
		UpdateExplanationRules rules = UpdateExplanationRules.load("v1");
		UpdateExplanationRules versioned = new UpdateExplanationRules(promptVersion, rules.explainPrompt(),
			rules.reviewPrompt(), rules.forbidden(), rules.legalTermExceptions());
		return new UpdateExplainService(mapper, new UpdateExplanationStore(mapper), explainer,
			new UpdateExplanationChecker(versioned), versioned, new UpdateExplainCallCounter(clock, properties),
			properties, clock);
	}

	private UpdateExplainService service() {
		return service(120, "v1");
	}

	private Row collected(String sourceText) {
		return mapper.add(UpdateSource.DART, DAY, NOW_UTC.minusHours(1), UpdateStatus.COLLECTED, sourceText);
	}

	@Test
	@DisplayName("정상 응답은 통과한 항목만 해설로 저장하고 EXPLAINED가 된다")
	void explainsValidResponse() {
		Row row = collected(SOURCE);
		explainer.respond(VALID);

		BatchResult result = service().explainCollected();

		assertThat(row.status).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(row.explanation).contains("제3자배정증자");
		assertThat(row.promptVersion).isEqualTo("v1");
		assertThat(row.checkResult).contains("REVIEW").contains("\"droppedItemCount\":0");
		assertThat(explainer.reviewCalls).isEqualTo(1);
		assertThat(result.successCount()).isEqualTo(1);
	}

	@Test
	@DisplayName("표가 든 발췌는 '항목: 값' 줄로 바뀌어 LLM에 간다")
	void sendsPreprocessedTextToLlm() {
		collected(SOURCE);
		explainer.respond(VALID);

		service().explainCollected();

		assertThat(explainer.inputs.getFirst()).contains("기타주식 (주): 2,760,691").doesNotContain(" | ");
	}

	@Test
	@DisplayName("근거 불일치·숫자 불일치·금지 표현·영문 문장·스키마 오류 응답은 저장하지 않고 시도 횟수와 검사 이름을 남긴다")
	void failedChecksIncreaseAttemptCount() {
		String[][] cases = {{EVIDENCE_MISMATCH, "EVIDENCE"}, {NUMBER_MISMATCH, "NUMBER"}, {FORBIDDEN, "FORBIDDEN"},
			{ENGLISH, "LANGUAGE"}, {SCHEMA_ERROR, "SCHEMA"}};
		for (String[] testCase : cases) {
			Row row = collected(SOURCE);
			explainer.responses.clear();
			explainer.respond(testCase[0]);

			service().explainCollected();

			assertThat(row.status).as(testCase[1]).isEqualTo(UpdateStatus.COLLECTED);
			assertThat(row.attemptCount).as(testCase[1]).isEqualTo(1);
			assertThat(row.lastError).isEqualTo(testCase[1]);
			assertThat(row.explanation).isNull();
			row.status = UpdateStatus.HIDDEN;
		}
		assertThat(explainer.reviewCalls).as("규칙 검사에 걸리면 검사용 LLM을 부르지 않는다").isZero();
	}

	@Test
	@DisplayName("검사용 LLM이 금지 표현이나 숫자 대상 불일치를 답하면 그 시도는 실패다")
	void reviewFailureIncreasesAttemptCount() {
		Row row = collected(SOURCE);
		explainer.respond(VALID);
		explainer.verdicts.add(new UpdateExplainer.ReviewVerdict(false, true));

		service().explainCollected();

		assertThat(row.lastError).isEqualTo("REVIEW");
		assertThat(row.attemptCount).isEqualTo(1);
		assertThat(row.explanation).isNull();
	}

	@Test
	@DisplayName("한 실행에서 소식마다 한 번 시도하고, 3번 실패하면 FALLBACK이고 해설이 없으며 last_error에 검사 이름이 있다")
	void thirdFailureBecomesFallbackWithCheckName() {
		Row row = collected(SOURCE);
		explainer.respond(FORBIDDEN);
		UpdateExplainService service = service();

		service.explainCollected();
		assertThat(row.attemptCount).isEqualTo(1);
		service.explainCollected();
		service.explainCollected();

		assertThat(row.status).isEqualTo(UpdateStatus.FALLBACK);
		assertThat(row.attemptCount).isEqualTo(3);
		assertThat(row.lastError).isEqualTo("FORBIDDEN");
		assertThat(row.explanation).isNull();
	}

	@Test
	@DisplayName("GMS 오류는 시도 횟수를 올리지 않고 남은 소식을 미룬다")
	void gmsErrorDoesNotCountAttemptAndDefersRest() {
		Row first = collected(SOURCE);
		Row second = collected(SOURCE);
		explainer.unavailable = true;

		BatchResult result = service().explainCollected();

		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.errorMessage()).contains("미룬 소식 2건");
		assertThat(first.attemptCount).isZero();
		assertThat(second.attemptCount).isZero();
		assertThat(first.status).isEqualTo(UpdateStatus.COLLECTED);
	}

	@Test
	@DisplayName("GMS를 부를 수 없어 끝난 호출은 하루 호출 수에 세지 않는다")
	void unavailableCallIsNotCounted() {
		Row row = collected(SOURCE);
		UpdateExplainService service = service(2, "v1");
		explainer.unavailable = true;
		service.explainCollected();

		explainer.unavailable = false;
		explainer.respond(VALID);
		service.explainCollected();

		assertThat(row.status).as("한도 2회가 그대로 남아 있어 시도할 수 있다").isEqualTo(UpdateStatus.EXPLAINED);
	}

	@Test
	@DisplayName("GMS를 부를 수 없어도 원문 발췌가 없는 소식은 FALLBACK으로 두고, 실패 결과에 그때까지 센 건수를 남긴다")
	void gmsErrorStillHandlesNoSourceTextAndKeepsCounts() {
		Row explained = collected(SOURCE);
		Row blocked = collected(SOURCE);
		Row noText = collected(null);
		UpdateExplainService service = service();
		explainer.respond(VALID);
		explainer.unavailableAfter = 1;

		BatchResult result = service.explainCollected();

		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.totalCount()).isEqualTo(3);
		assertThat(result.successCount()).isEqualTo(1);
		assertThat(result.failCount()).as("발췌 없는 소식").isEqualTo(1);
		assertThat(explained.status).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(blocked.status).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(noText.status).isEqualTo(UpdateStatus.FALLBACK);
	}

	@Test
	@DisplayName("GMS가 한 소식의 요청을 거절(400)하면 그 소식만 시도 실패로 세고 다음 소식은 이어서 시도한다")
	void rejectedRequestCountsAsAttemptAndContinues() {
		Row first = collected(SOURCE);
		Row second = collected(SOURCE);
		explainer.rejected = true;

		BatchResult result = service().explainCollected();

		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		assertThat(first.attemptCount).isEqualTo(1);
		assertThat(first.lastError).isEqualTo("REJECTED");
		assertThat(second.attemptCount).isEqualTo(1);
	}

	@Test
	@DisplayName("하루 호출 한도에 닿아도 원문 발췌가 없는 소식은 LLM 없이 FALLBACK으로 둔다")
	void noSourceTextHandledAfterDailyLimit() {
		Row first = collected(SOURCE);
		Row second = collected(SOURCE);
		Row noText = collected(null);
		explainer.respond(VALID);

		service(2, "v1").explainCollected();

		assertThat(first.status).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(second.status).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(noText.status).isEqualTo(UpdateStatus.FALLBACK);
		assertThat(noText.lastError).isEqualTo("NO_SOURCE_TEXT");
	}

	@Test
	@DisplayName("GMS가 거절(400)한 호출도 GMS로 나간 요청이라 하루 호출 수에 센다")
	void rejectedCallCountsTowardDailyLimit() {
		Row first = collected(SOURCE);
		Row second = collected(SOURCE);
		Row third = collected(SOURCE);
		explainer.rejected = true;

		service(3, "v1").explainCollected();

		assertThat(first.attemptCount).isEqualTo(1);
		assertThat(second.attemptCount).isEqualTo(1);
		assertThat(third.attemptCount).as("거절 2번으로 남은 1회로는 시작하지 않는다").isZero();
	}

	@Test
	@DisplayName("하루 해설 호출 한도가 모자라면 시도 횟수를 올리지 않고 다음 실행으로 미룬다")
	void dailyLimitDefersRestWithoutCounting() {
		Row first = collected(SOURCE);
		Row second = collected(SOURCE);
		explainer.respond(VALID);
		UpdateExplainService service = service(3, "v1");

		service.explainCollected();

		assertThat(explainer.inputs).as("시도 한 번에 2회가 들어 남은 1회로는 시작하지 않는다").hasSize(1);
		assertThat(first.status).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(second.status).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(second.attemptCount).isZero();
	}

	@Test
	@DisplayName("수집하고 24시간이 지나도 COLLECTED인 소식은 FALLBACK이 되고 LLM을 부르지 않는다")
	void collectedOver24HoursBecomesFallback() {
		Row old = mapper.add(UpdateSource.SEC, DAY.minusDays(1), NOW_UTC.minusHours(24), UpdateStatus.COLLECTED,
			SOURCE);

		service().explainCollected();

		assertThat(old.status).isEqualTo(UpdateStatus.FALLBACK);
		assertThat(old.lastError).isEqualTo("EXPIRED");
		assertThat(explainer.inputs).isEmpty();
	}

	@Test
	@DisplayName("원문 발췌가 없는 COLLECTED 소식은 LLM을 부르지 않고 FALLBACK이 된다")
	void noSourceTextBecomesFallbackWithoutLlm() {
		Row row = collected(null);

		service().explainCollected();

		assertThat(row.status).isEqualTo(UpdateStatus.FALLBACK);
		assertThat(row.lastError).isEqualTo("NO_SOURCE_TEXT");
		assertThat(explainer.inputs).isEmpty();
	}

	@Test
	@DisplayName("다시 만들기는 옛 프롬프트 버전 해설과 FALLBACK 소식만 시도 횟수 0부터 다시 만들고, 이 실행에서 최대 3번 시도한다")
	void regenerateRetriesUpToThreeFromZero() {
		Row old = mapper.add(UpdateSource.DART, DAY, NOW_UTC, UpdateStatus.EXPLAINED, SOURCE);
		old.promptVersion = "v1";
		old.explanation = "{}";
		Row current = mapper.add(UpdateSource.DART, DAY, NOW_UTC, UpdateStatus.EXPLAINED, SOURCE);
		current.promptVersion = "v2";
		Row fallback = mapper.add(UpdateSource.SEC, DAY, NOW_UTC, UpdateStatus.FALLBACK, SOURCE);
		fallback.attemptCount = 3;
		Row hidden = mapper.add(UpdateSource.DART, DAY, NOW_UTC, UpdateStatus.HIDDEN, SOURCE);
		Row skipped = mapper.add(UpdateSource.DART, DAY, NOW_UTC, UpdateStatus.SKIPPED, SOURCE);
		explainer.respond(FORBIDDEN, FORBIDDEN, VALID);
		UpdateExplainService service = service(120, "v2");

		service.regenerate(UpdateRegeneration.OLD_PROMPT_VERSION);
		explainer.respond(VALID);
		service.regenerate(UpdateRegeneration.FALLBACK);

		assertThat(old.status).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(old.promptVersion).isEqualTo("v2");
		assertThat(old.attemptCount).as("0부터 세어 두 번 실패 뒤 성공").isEqualTo(2);
		assertThat(fallback.status).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(fallback.attemptCount).isZero();
		assertThat(hidden.status).isEqualTo(UpdateStatus.HIDDEN);
		assertThat(skipped.status).isEqualTo(UpdateStatus.SKIPPED);
		assertThat(explainer.inputs).hasSize(4);
		assertThat(current.attemptCount).isZero();
	}

	@Test
	@DisplayName("다시 만들기에서 3번 실패해도 옛 해설과 EXPLAINED를 그대로 두고 실패 기록만 남긴다")
	void regenerateFailureKeepsOldExplanation() {
		Row old = mapper.add(UpdateSource.DART, DAY, NOW_UTC, UpdateStatus.EXPLAINED, SOURCE);
		old.promptVersion = "v1";
		old.explanation = "{}";
		explainer.respond(FORBIDDEN);

		service(120, "v2").regenerate(UpdateRegeneration.OLD_PROMPT_VERSION);

		assertThat(old.status).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(old.explanation).isEqualTo("{}");
		assertThat(old.promptVersion).as("옛 버전 그대로라 다음 다시 만들기에서 또 대상이 된다").isEqualTo("v1");
		assertThat(old.attemptCount).isEqualTo(3);
		assertThat(old.lastError).isEqualTo("FORBIDDEN");
	}

	@Test
	@DisplayName("다시 만들기에서 실패한 대상은 뒤로 가서, 같은 요청을 다시 부르면 아직 시도하지 않은 대상부터 만든다")
	void regenerationMovesFailedTargetBack() {
		Row failing = mapper.add(UpdateSource.DART, DAY, NOW_UTC.minusHours(2), UpdateStatus.EXPLAINED, SOURCE);
		failing.promptVersion = "v1";
		Row waiting = mapper.add(UpdateSource.DART, DAY, NOW_UTC.minusHours(1), UpdateStatus.EXPLAINED, SOURCE);
		waiting.promptVersion = "v1";
		explainer.respond(FORBIDDEN, FORBIDDEN, FORBIDDEN);

		service(4, "v2").regenerate(UpdateRegeneration.OLD_PROMPT_VERSION);
		explainer.respond(VALID);
		service(2, "v2").regenerate(UpdateRegeneration.OLD_PROMPT_VERSION);

		assertThat(failing.promptVersion).isEqualTo("v1");
		assertThat(failing.attemptCount).isEqualTo(3);
		assertThat(waiting.promptVersion).as("다음 요청은 실패한 대상이 아니라 기다리던 대상부터 만든다").isEqualTo("v2");
		assertThat(waiting.status).isEqualTo(UpdateStatus.EXPLAINED);
	}

	@Test
	@DisplayName("다시 만들기를 한도 때문에 시작하지 못한 대상은 옛 시도 횟수와 실패 이유를 그대로 둔다")
	void regenerationKeepsFailureRecordWhenNotAttempted() {
		Row fallback = mapper.add(UpdateSource.SEC, DAY, NOW_UTC, UpdateStatus.FALLBACK, SOURCE);
		fallback.attemptCount = 3;
		fallback.lastError = "FORBIDDEN";

		service(1, "v1").regenerate(UpdateRegeneration.FALLBACK);

		assertThat(explainer.inputs).isEmpty();
		assertThat(fallback.attemptCount).isEqualTo(3);
		assertThat(fallback.lastError).isEqualTo("FORBIDDEN");
	}

	@Test
	@DisplayName("로그에는 소식 ID와 검사 이름만 남기고 원문 발췌·해설·프롬프트는 남기지 않는다")
	void logsOnlyItemIdAndCheckName(CapturedOutput output) {
		collected(SOURCE);
		collected(SOURCE);
		explainer.respond(FORBIDDEN, VALID);

		service().explainCollected();

		assertThat(output.getAll()).contains("updateId=1").contains("check=FORBIDDEN")
			.doesNotContain("제3자배정증자").doesNotContain("기대돼요").doesNotContain("2,760,691")
			.doesNotContain(UpdateExplanationRules.load("v1").explainPrompt().lines().findFirst().orElseThrow());
	}
}
