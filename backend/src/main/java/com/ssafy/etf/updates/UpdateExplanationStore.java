package com.ssafy.etf.updates;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

/**
 * 해설과 소식 상태를 한 트랜잭션으로 바꾼다. 해설만 쓰이고 상태가 {@code COLLECTED}로 남지 않게 한다.
 */
@Service
public class UpdateExplanationStore {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final UpdateExplanationMapper mapper;

	public UpdateExplanationStore(UpdateExplanationMapper mapper) {
		this.mapper = mapper;
	}

	/**
	 * @param checkResult 통과한 검사와 버린 항목 수(erd.md 9절)
	 */
	@Transactional
	public void saveExplained(long id, UpdateExplanation explanation, String model, String promptVersion,
		CheckResult checkResult, LocalDateTime now) {
		mapper.upsertExplanation(id, JSON.writeValueAsString(explanation), model, promptVersion,
			JSON.writeValueAsString(checkResult), now);
		mapper.markExplained(id, now);
	}

	/** 다시 만들기의 첫 실패: 옛 시도 횟수·실패 이유를 지우고 이번 실패를 1번째로 남기는 일을 한 번에 한다 */
	@Transactional
	public void restartFailures(long id, UpdateCheck check, LocalDateTime now) {
		mapper.resetAttempts(id, now);
		mapper.recordFailure(id, check.name(), false, now);
	}

	/**
	 * @param passedChecks 통과한 검사 이름(순서대로)
	 * @param droppedItemCount 근거·숫자 대조로 버린 항목 수
	 */
	public record CheckResult(java.util.List<UpdateCheck> passedChecks, int droppedItemCount) {
	}
}
