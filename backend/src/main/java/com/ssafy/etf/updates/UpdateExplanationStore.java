package com.ssafy.etf.updates;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

/**
 * 해설과 소식 상태를 한 트랜잭션으로 바꾼다. 해설만 쓰이고 상태가 남거나, 상태만 바뀌고 옛 해설이 남지 않게 한다.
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

	/** 다시 만들기에서 3번 실패: 옛 해설을 지우고 기본 문구로 둔다 */
	@Transactional
	public void fallbackAfterFailure(long id, UpdateCheck check, LocalDateTime now) {
		mapper.deleteExplanation(id);
		mapper.recordFailure(id, check.name(), true, now);
	}

	/**
	 * @param passedChecks 통과한 검사 이름(순서대로)
	 * @param droppedItemCount 근거·숫자 대조로 버린 항목 수
	 */
	public record CheckResult(java.util.List<UpdateCheck> passedChecks, int droppedItemCount) {
	}
}
