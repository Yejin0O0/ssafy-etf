package com.ssafy.etf.updates;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.ssafy.etf.datacollect.BatchStartResult;
import com.ssafy.etf.datacollect.InitialLoadCommand;

/**
 * ETF 소식 자동 실행 (data-pipeline.md 'ETF 소식 수집' 작업 표). 한국 시각 기준이다.
 * <ul>
 *   <li>기업 연결표 동기화: 매주 월요일 06:30.</li>
 *   <li>공시 수집: 07:00, 12:00, 18:00. DART 다음 SEC를 돌고 바로 뒤에 소식 해설을 돈다. 18:00에는 이어서 기준금리(ECOS)를 받는다.</li>
 *   <li>보관 정리: 매일 03:00. 다른 소식 작업이 돌고 있어 시작하지 못하면 04:00~06:00 매시 다시 시도한다.</li>
 *   <li>{@code etf.batch.enabled}가 false면 등록하지 않는다(BE 컨벤션 9절). 수동 실행은 관리 API로 한다.</li>
 *   <li>초기 적재 명령으로 켠 프로세스에서는 돌지 않는다.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)
public class UpdateCollectJob {

	private static final Logger log = LoggerFactory.getLogger(UpdateCollectJob.class);

	private final UpdateBatchService batchService;
	private final boolean initialLoad;
	/** 오늘 보관 정리를 아직 시작하지 못했다. 03:00에 켜고 시작하면 끈다 */
	private volatile boolean cleanupPending;

	public UpdateCollectJob(UpdateBatchService batchService, ApplicationArguments arguments) {
		this.batchService = batchService;
		this.initialLoad = InitialLoadCommand.isRequested(arguments.getSourceArgs());
	}

	@Scheduled(cron = "0 30 6 * * MON", zone = "Asia/Seoul")
	public void syncCompanies() {
		if (skip()) {
			return;
		}
		batchService.startCompanySync();
	}

	@Scheduled(cron = "0 0 7,12 * * *", zone = "Asia/Seoul")
	public void collectDisclosures() {
		if (skip()) {
			return;
		}
		batchService.startDisclosureCollection();
	}

	@Scheduled(cron = "0 0 18 * * *", zone = "Asia/Seoul")
	public void collectEvening() {
		if (skip()) {
			return;
		}
		batchService.startEveningCollection();
	}

	@Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
	public void cleanupExpired() {
		if (skip()) {
			return;
		}
		cleanupPending = true;
		tryCleanup();
	}

	/** 03:00에 다른 소식 작업의 잠금에 걸려 시작하지 못한 보관 정리를 다시 시도한다 */
	@Scheduled(cron = "0 0 4-6 * * *", zone = "Asia/Seoul")
	public void retryCleanup() {
		if (skip() || !cleanupPending) {
			return;
		}
		tryCleanup();
	}

	private void tryCleanup() {
		if (batchService.startCleanup() instanceof BatchStartResult.AlreadyRunning) {
			log.info("다른 소식 작업이 돌고 있어 보관 정리를 다음 정시에 다시 시도한다");
			return;
		}
		cleanupPending = false;
	}

	private boolean skip() {
		if (initialLoad) {
			log.info("초기 적재 명령으로 켠 프로세스라 ETF 소식 자동 실행을 하지 않는다");
		}
		return initialLoad;
	}
}
