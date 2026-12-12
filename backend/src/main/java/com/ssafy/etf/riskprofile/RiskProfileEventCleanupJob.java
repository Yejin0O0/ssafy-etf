package com.ssafy.etf.riskprofile;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 보관 기간(90일)이 지난 지표 이벤트를 정리한다 (MVP-T11 보충). {@code etf.batch.enabled}가 false면 등록하지
 * 않는다(BE 컨벤션 9절).
 */
@Component
@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)
public class RiskProfileEventCleanupJob {

	private final RiskProfileEventService riskProfileEventService;

	public RiskProfileEventCleanupJob(RiskProfileEventService riskProfileEventService) {
		this.riskProfileEventService = riskProfileEventService;
	}

	@Scheduled(cron = "0 50 4 * * *", zone = "Asia/Seoul")
	public void run() {
		riskProfileEventService.cleanUpEvents();
	}
}
