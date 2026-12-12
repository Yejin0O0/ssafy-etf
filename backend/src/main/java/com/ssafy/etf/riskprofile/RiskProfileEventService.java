package com.ssafy.etf.riskprofile;

import java.time.Clock;
import java.time.Duration;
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

	/** 보관 기간 (MVP-T11 보충). 지표는 이 기간 안에서 계산한다 */
	public static final Duration RETENTION = Duration.ofDays(90);
	private static final int CLEANUP_BATCH_SIZE = 1000;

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
		if (RiskProfileEvent.RESULT_REACHED.equals(event.eventType())
			&& !riskProfileEventMapper.existsResponseLog(event.attemptId())) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "제출하지 않은 시도입니다.");
		}
		if (RiskProfileEvent.CANDIDATE_CLICK.equals(event.eventType())
			&& !riskProfileEventMapper.existsEtf(event.etfTicker())) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "없는 종목코드입니다.");
		}
		// 거절할 요청이 한도를 쓰지 않게 검증 뒤에 센다
		if (!writeLimiter.tryAcquire(clientIp, event)) {
			return;
		}
		riskProfileEventMapper.insert(event, LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
	}

	private LocalDateTime retentionCutoff() {
		return LocalDateTime.ofInstant(clock.instant().minus(RETENTION), ZoneOffset.UTC);
	}

	/**
	 * 하루 한 번 정리 (MVP-T11 보충). 기록한 지 90일이 지난 시도 ID 없는 이벤트(공유 클릭·공유 화면 조회·ETF 후보 클릭)를
	 * 지운다. 시작·결과 도달은 지우지 않는다. 행의 UNIQUE(시도 ID, 종류)가 정리 뒤에도 같은 시도의 재전송을 막아야 하기
	 * 때문이다. 시도당 최대 2행이고 쓰기 한도를 받는다. 응답 로그는 지우지 않는다(MVP-T10).
	 */
	public void cleanUpEvents() {
		cleanUpEvents(CLEANUP_BATCH_SIZE);
	}

	/**
	 * 한 트랜잭션으로 묶지 않고 {@code batchSize}건씩 나눠 지운다. DELETE 하나가 끝날 때마다 잠금이 풀려 그 사이 이벤트 기록이
	 * 기다리지 않는다.
	 */
	void cleanUpEvents(int batchSize) {
		LocalDateTime cutoff = retentionCutoff();
		while (riskProfileEventMapper.deleteRepeatableEventsBefore(cutoff, batchSize) == batchSize) {
			// 남은 만료 행이 있을 수 있다
		}
	}
}
