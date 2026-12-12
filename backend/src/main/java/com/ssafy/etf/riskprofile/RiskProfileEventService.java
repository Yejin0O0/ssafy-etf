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
	 * @throws BusinessException 제출하지 않은 시도의 결과 도달, 제출한 지 보관 기간(90일)이 지난 시도의 시작·결과 도달, 없는
	 *         종목의 후보 클릭이면 {@code INVALID_INPUT}
	 */
	@Transactional
	public void record(RiskProfileEvent event, String clientIp) {
		if (event.attemptId() != null) {
			validateAttempt(event);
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

	/**
	 * 정리로 이벤트 행과 함께 시도별 중복 방지 키(UNIQUE)도 사라진다. 그래서 제출한 지 보관 기간이 지난 시도의 시작·결과 도달은
	 * 받지 않아, 정리된 시도의 재전송이 지금 기간 집계에 다시 들어가지 않게 한다(MVP-T11 보충). 이벤트 행은 제출 뒤에 생기므로
	 * 행이 정리된 시도는 늘 제출한 지 보관 기간이 지났다.
	 */
	private void validateAttempt(RiskProfileEvent event) {
		LocalDateTime submittedAt = riskProfileEventMapper.findSubmittedAt(event.attemptId());
		if (submittedAt == null) {
			if (RiskProfileEvent.RESULT_REACHED.equals(event.eventType())) {
				throw new BusinessException(CommonErrorCode.INVALID_INPUT, "제출하지 않은 시도입니다.");
			}
			return;
		}
		if (!submittedAt.isAfter(retentionCutoff())) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "보관 기간이 지난 시도입니다.");
		}
	}

	private LocalDateTime retentionCutoff() {
		return LocalDateTime.ofInstant(clock.instant().minus(RETENTION), ZoneOffset.UTC);
	}

	/**
	 * 하루 한 번 정리 (MVP-T11 보충). 기록한 지 90일이 지난 이벤트를 지운다. 응답 로그는 지우지 않는다(MVP-T10).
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
		while (riskProfileEventMapper.deleteEventsBefore(cutoff, batchSize) == batchSize) {
			// 남은 만료 행이 있을 수 있다
		}
	}
}
