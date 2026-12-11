package com.ssafy.etf.riskprofile;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 비회원 임시 결과를 정리한다 (MVP-T12, ERD 3-1). {@code etf.batch.enabled}가 false면 등록하지 않는다(BE 컨벤션 9절).
 */
@Component
@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)
public class RiskProfileGuestResultCleanupJob {

	private final RiskProfileResultService riskProfileResultService;

	public RiskProfileGuestResultCleanupJob(RiskProfileResultService riskProfileResultService) {
		this.riskProfileResultService = riskProfileResultService;
	}

	@Scheduled(cron = "0 40 4 * * *", zone = "Asia/Seoul")
	public void run() {
		riskProfileResultService.cleanUpGuestResults();
	}
}
