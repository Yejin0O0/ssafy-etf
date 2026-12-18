package com.ssafy.etf.updates;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 공개된 구성종목으로 대상 기업을 다시 판정한다 (UPD-07 보충 '대상 기업', data-pipeline.md '수집 범위와 이어 받기').
 * <ul>
 *   <li>연결표에 있는 후보만 대상이다. 대상에서 빠진 기업은 행을 지우지 않고 플래그만 끈다.</li>
 *   <li>새로 대상이 된 기업은 거슬러 받기 플래그를 켠다.</li>
 *   <li>연결 행이 없는 후보가 있으면, 요청한 경우 그 시장의 목록을 한 번 다시 받아 upsert한 뒤 판정한다.
 *   국내 ETF가 담은 미국 상장 ETF처럼 목록에 없는 종목이 남으면 실행마다 한 번 다시 받을 수 있다.</li>
 * </ul>
 */
@Service
public class UpdateTargetService {

	private static final Logger log = LoggerFactory.getLogger(UpdateTargetService.class);

	private final UpdateHoldingMapper holdingMapper;
	private final UpdateCompanyMapper companyMapper;
	private final UpdateCompanyDirectoryService directoryService;

	public UpdateTargetService(UpdateHoldingMapper holdingMapper, UpdateCompanyMapper companyMapper,
		UpdateCompanyDirectoryService directoryService) {
		this.holdingMapper = holdingMapper;
		this.companyMapper = companyMapper;
		this.directoryService = directoryService;
	}

	/**
	 * 한 시장의 대상을 판정한다.
	 *
	 * @param refetchMissing 연결 행이 없는 후보가 있으면 목록을 한 번 다시 받는다. 목록 호출 실패는 {@link UpdateCallException}으로 던진다
	 * @return 판정 뒤 대상 기업 수
	 */
	public int judge(CompanyMarket market, boolean refetchMissing) {
		Set<String> candidates = UpdateTargetJudge.candidates(holdingMapper.findListedHoldings(),
			new HashSet<>(holdingMapper.findEtfTickers())).stream()
			.filter(ref -> ref.market() == market)
			.map(UpdateCompanyRef::companyKey)
			.collect(Collectors.toSet());
		List<UpdateCompany> companies = companyMapper.findByMarket(market);
		if (refetchMissing && hasMissing(candidates, companies)) {
			log.info("연결 행이 없는 대상 후보가 있어 기업 목록을 다시 받는다: market={}", market);
			directoryService.sync(market);
			companies = companyMapper.findByMarket(market);
		}
		return applyFlags(candidates, companies);
	}

	private static boolean hasMissing(Set<String> candidates, List<UpdateCompany> companies) {
		Set<String> linked = companies.stream().map(UpdateCompany::companyKey).collect(Collectors.toSet());
		return !linked.containsAll(candidates);
	}

	private int applyFlags(Set<String> candidates, List<UpdateCompany> companies) {
		List<Long> newTargets = new ArrayList<>();
		List<Long> leaving = new ArrayList<>();
		int targets = 0;
		for (UpdateCompany company : companies) {
			boolean target = candidates.contains(company.companyKey());
			if (target) {
				targets++;
			}
			if (target && !company.isTarget()) {
				newTargets.add(company.id());
			} else if (!target && (company.isTarget() || company.needsBackfill())) {
				leaving.add(company.id());
			}
		}
		if (!newTargets.isEmpty()) {
			companyMapper.updateFlags(newTargets, true, true);
		}
		if (!leaving.isEmpty()) {
			companyMapper.updateFlags(leaving, false, false);
		}
		return targets;
	}
}
