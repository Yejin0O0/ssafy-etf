package com.ssafy.etf.riskprofile;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 테스트·공유 흐름의 지표 이벤트 기록 (MVP-T11). 회원 ID는 받지도 남기지도 않는다.
 */
@Service
public class RiskProfileEventService {

	private final RiskProfileEventMapper riskProfileEventMapper;
	private final Clock clock;

	public RiskProfileEventService(RiskProfileEventMapper riskProfileEventMapper, Clock clock) {
		this.riskProfileEventMapper = riskProfileEventMapper;
		this.clock = clock;
	}

	/**
	 * 이벤트를 남긴다. 같은 시도의 시작·결과 도달이 이미 있으면 새 행 없이 성공한다.
	 */
	@Transactional
	public void record(RiskProfileEvent event) {
		riskProfileEventMapper.insert(event, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
	}
}
