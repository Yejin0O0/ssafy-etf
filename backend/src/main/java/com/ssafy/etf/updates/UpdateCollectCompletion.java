package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공시 수집이 모두 성공했을 때 거슬러 받기 플래그를 끄고 출처 상태를 넘긴다(data-pipeline.md '수집 범위와 이어 받기'). 한 트랜잭션이라 상태
 * 기록이 실패하면 플래그도 켜진 채 남아, 실패한 실행이 플래그만 꺼 두지 않는다. 저장한 소식은 이 트랜잭션에 넣지 않는다.
 */
@Service
public class UpdateCollectCompletion {

	private final UpdateCompanyMapper companyMapper;
	private final UpdateSourceStateMapper stateMapper;

	public UpdateCollectCompletion(UpdateCompanyMapper companyMapper, UpdateSourceStateMapper stateMapper) {
		this.companyMapper = companyMapper;
		this.stateMapper = stateMapper;
	}

	/**
	 * @param firstRun 출처 상태가 없던 첫 수집이면 참. 받은 구간이 거슬러 받기 구간을 덮으므로 그 시장의 플래그를 모두 끈다
	 * @param backfilled 거슬러 받기를 마친 연결 행 id. 첫 수집이면 쓰지 않는다
	 */
	@Transactional
	public void complete(UpdateSource source, CompanyMarket market, boolean firstRun, Collection<Long> backfilled,
		LocalDateTime succeededAt, LocalDate lastSuccessDate) {
		if (firstRun) {
			companyMapper.clearBackfillByMarket(market);
		} else {
			backfilled.forEach(companyMapper::clearBackfill);
		}
		stateMapper.upsert(source, succeededAt, lastSuccessDate);
	}
}
