package com.ssafy.etf.etf;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 홈 캐러셀의 오늘의 INDEX 세트 (MVP-H02, ADR 0034, {@code docs/data/home-index.md}).
 */
@Service
public class HomeEtfIndexService {

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");
	/** 앞 카드 다섯 장이 모두 겹쳐도 뒤 카드가 고를 수 있는 후보 수 */
	private static final int CANDIDATE_LIMIT = HomeIndex.SET_SIZE;

	private final HomeEtfIndexMapper homeEtfIndexMapper;
	private final Clock clock;

	public HomeEtfIndexService(HomeEtfIndexMapper homeEtfIndexMapper, Clock clock) {
		this.homeEtfIndexMapper = homeEtfIndexMapper;
		this.clock = clock;
	}

	/**
	 * 오늘 세트를 만든다. Clock은 UTC라서 날짜는 반드시 KST로 구한다. 카드 순서대로 대표를 고르고, 앞 카드가 쓴 ETF는 건너뛴다.
	 * 읽기 전용 트랜잭션 하나로 여섯 조회를 같은 공개본에서 읽는다.
	 */
	@Transactional(readOnly = true)
	public HomeEtfIndexResponse today() {
		LocalDate today = LocalDate.now(clock.withZone(KST));
		Set<String> used = new HashSet<>();
		List<HomeEtfIndexItem> items = new ArrayList<>(HomeIndex.SET_SIZE);
		for (HomeIndex homeIndex : HomeIndex.setOf(today)) {
			HomeEtfIndexItem item = homeEtfIndexMapper.findCandidates(homeIndex, CANDIDATE_LIMIT).stream()
				.filter(candidate -> used.add(candidate.getTicker()))
				.findFirst()
				.map(candidate -> HomeEtfIndexItem.of(homeIndex, candidate))
				.orElseGet(() -> HomeEtfIndexItem.empty(homeIndex));
			items.add(item);
		}
		return new HomeEtfIndexResponse(today, List.copyOf(items));
	}
}
