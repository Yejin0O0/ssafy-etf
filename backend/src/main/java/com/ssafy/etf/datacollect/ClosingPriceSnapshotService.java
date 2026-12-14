package com.ssafy.etf.datacollect;

import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공개할 때 종가 스냅샷을 준비 테이블({@code etf_current_price_staging})에 다시 만든다 (MVP-L01, Issue #211). 공개본 전환이 공개 트랜잭션
 * 안에서 부르고, 준비 테이블을 공개 테이블로 옮기는 일은 공개본 전환이 한다(ADR 0030). 준비 테이블은 비우지 않고 upsert하며,
 * 다시 만든 결과에 없는 행만 지운다. 공개 테이블에서 행을 지우는 일은 하지 않는다.
 */
@Service
public class ClosingPriceSnapshotService {

	private static final Logger log = LoggerFactory.getLogger(ClosingPriceSnapshotService.class);

	private final ClosingPriceSnapshotMapper mapper;

	public ClosingPriceSnapshotService(ClosingPriceSnapshotMapper mapper) {
		this.mapper = mapper;
	}

	/**
	 * 준비 테이블의 종목마다 목표 거래일 이하의 가장 최근 실제 시세 행으로 종가 스냅샷을 만든다. 그 행의 기준일이 가격 기준일이고, 목표 거래일보다 이르면 등락률·
	 * 거래대금은 비우고, 상장 상태인 ETF는 종가 미갱신이다. 목표 거래일 이하 실제 시세 행이 없는 종목과 준비 종목이 아닌
	 * 종목의 행은 남기지 않는다.
	 *
	 * @param targetBaseDate 공개할 목표 거래일
	 */
	@Transactional
	public void rebuild(LocalDate targetBaseDate) {
		int deleted = mapper.deleteOutsideSnapshot(targetBaseDate);
		int affected = mapper.upsertFromLatestPrice(targetBaseDate);
		log.info("종가 스냅샷을 준비 테이블에 다시 만들었다: targetBaseDate={}, affectedRows={}, deletedRows={}", targetBaseDate,
			affected, deleted);
	}
}
