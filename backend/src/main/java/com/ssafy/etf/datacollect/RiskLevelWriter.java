package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 위험 수준 계산 결과를 준비 테이블 {@code etf_risk_level_staging}에 쓴다 (ADR 0030). 공개 테이블은 공개본 전환이 옮긴다.
 */
@Service
public class RiskLevelWriter {

	private final RiskLevelMapper mapper;

	public RiskLevelWriter(RiskLevelMapper mapper) {
		this.mapper = mapper;
	}

	/** 결과 전체와 {@code RISK_CALC} 이력을 한 트랜잭션에서 커밋한다. 하나라도 실패하면 둘 다 남지 않는다 */
	@Transactional
	public void save(BatchRunContext context, BatchAttempt attempt, LocalDate baseDate, List<RiskLevelResult> results,
		BatchResult result) {
		write(baseDate, results);
		context.finishInTransaction(attempt, result);
	}

	/** 계산 작업이 실패했을 때 빈 주간 구간·미해결 조정 ETF만 {@code null}로 바꾼다. 다른 ETF의 이전 값은 그대로다 */
	@Transactional
	public void saveUnavailable(LocalDate baseDate, List<RiskLevelResult> unavailable) {
		write(baseDate, unavailable);
	}

	private void write(LocalDate baseDate, List<RiskLevelResult> results) {
		if (!results.isEmpty()) {
			mapper.upsertStaging(baseDate, results);
		}
	}
}
