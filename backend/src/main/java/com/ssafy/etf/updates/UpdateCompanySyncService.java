package com.ssafy.etf.updates;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchStatus;

/**
 * 기업 연결표 동기화({@code UPDATE_COMPANY_SYNC}, 매주 월요일 06:30). DART 고유번호 목록과 SEC 티커–CIK 목록을 받아 upsert하고 두 시장의 대상을
 * 판정한다. 이미 목록을 받았으므로 판정 때 다시 받지 않는다.
 */
@Service
public class UpdateCompanySyncService {

	private static final Logger log = LoggerFactory.getLogger(UpdateCompanySyncService.class);

	private final UpdateCompanyDirectoryService directoryService;
	private final UpdateTargetService targetService;

	public UpdateCompanySyncService(UpdateCompanyDirectoryService directoryService,
		UpdateTargetService targetService) {
		this.directoryService = directoryService;
		this.targetService = targetService;
	}

	public BatchResult sync() {
		try {
			int companies = directoryService.sync(CompanyMarket.KR) + directoryService.sync(CompanyMarket.US);
			int targets = targetService.judge(CompanyMarket.KR, false) + targetService.judge(CompanyMarket.US, false);
			log.info("기업 연결표 동기화 성공: companies={}, targets={}", companies, targets);
			return BatchResult.success(companies, companies, 0);
		} catch (UpdateCallException e) {
			log.warn("기업 연결표 동기화 실패: type={}, reason={}", e.errorType(), e.getMessage());
			return new BatchResult(BatchStatus.FAILED, null, null, null, e.errorType(), e.getMessage());
		}
	}
}
