package com.ssafy.etf.riskprofile;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

/**
 * 테스트·공유 흐름의 지표 이벤트 기록 (MVP-T11). 회원 ID는 받지도 남기지도 않는다.
 */
@Service
public class RiskProfileEventService {

	private final RiskProfileEventMapper riskProfileEventMapper;
	private final RiskProfileEventWriteLimiter writeLimiter;
	private final Clock clock;

	public RiskProfileEventService(RiskProfileEventMapper riskProfileEventMapper,
		RiskProfileEventWriteLimiter writeLimiter, Clock clock) {
		this.riskProfileEventMapper = riskProfileEventMapper;
		this.writeLimiter = writeLimiter;
		this.clock = clock;
	}

	/**
	 * 이벤트를 남긴다. 같은 시도의 시작·결과 도달이 이미 있으면 새 행 없이 성공한다. 로그인 없이 부를 수 있어 지표를 부풀리지
	 * 못하게, 결과 도달은 제출한 시도에만, ETF 후보 클릭은 있는 종목에만 남긴다. 요청자의 쓰기 한도를 넘으면 남기지 않고 성공한다
	 * (MVP-T11 보충).
	 *
	 * @param clientIp 요청자 IP. 쓰기 한도를 센다
	 * @throws BusinessException 제출하지 않은 시도의 결과 도달이거나 없는 종목의 후보 클릭이면 {@code INVALID_INPUT}
	 */
	@Transactional
	public void record(RiskProfileEvent event, String clientIp) {
		if (!writeLimiter.tryAcquire(clientIp, event)) {
			return;
		}
		if (RiskProfileEvent.RESULT_REACHED.equals(event.eventType())
			&& !riskProfileEventMapper.existsResponseLog(event.attemptId())) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "제출하지 않은 시도입니다.");
		}
		if (RiskProfileEvent.CANDIDATE_CLICK.equals(event.eventType())
			&& !riskProfileEventMapper.existsEtf(event.etfTicker())) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "없는 종목코드입니다.");
		}
		riskProfileEventMapper.insert(event, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
	}
}
