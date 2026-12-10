package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.pagination.PageInfo;

/**
 * 일반 목록 조회 (MVP-L01·L02)와 검색어로 좁힌 검색 중 목록 (MVP-S01·S02). page/size 페이지네이션과 기준일 확인은 ADR 0013을 따른다.
 */
@Service
public class EtfListService {

	private final EtfListMapper etfListMapper;

	public EtfListService(EtfListMapper etfListMapper) {
		this.etfListMapper = etfListMapper;
	}

	/**
	 * 한 페이지를 조회한다. 읽기 전용 트랜잭션 하나로 기준일·개수·행을 같은 스냅샷에서 읽는다.
	 *
	 * @param keyword 검색어. {@code null}이면 좁히지 않고(관련도순은 순자산총액순), 있으면 맞는 ETF로 좁힌다(검색 중 목록, MVP-S02)
	 * @param baseDate 첫 페이지에서 받은 기준일. 주면 서버 기준일과 같아야 하고, 다르면 기준일 바뀜(409)이다
	 */
	@Transactional(readOnly = true)
	public EtfListResponse list(SearchKeyword keyword, EtfListSort sort, int page, int size, LocalDate baseDate) {
		LocalDate publishedBaseDate = etfListMapper.findPublishedBaseDate();
		if (baseDate != null && !Objects.equals(baseDate, publishedBaseDate)) {
			String server = publishedBaseDate == null ? "아직 공개 전" : publishedBaseDate.toString();
			throw new BusinessException(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED,
				"요청 기준일 " + baseDate + "이 서버 기준일(" + server + ")과 다릅니다.");
		}
		long offset = (long)page * size;
		if (keyword == null) {
			long totalCount = etfListMapper.countListed();
			var items = etfListMapper.findPage(sort.withoutKeyword(), offset, size, null)
				.stream()
				.map(EtfListItem::from)
				.toList();
			return response(items, publishedBaseDate, page, size, totalCount);
		}
		List<EtfSearchMatch> matches = match(keyword);
		if (matches.isEmpty()) {
			return response(List.of(), publishedBaseDate, page, size, 0);
		}
		Map<String, SearchMatchType> matchTypes = matches.stream()
			.collect(Collectors.toMap(EtfSearchMatch::getTicker, EtfSearchMatch::getMatchType));
		var items = etfListMapper.findPage(sort, offset, size, matches)
			.stream()
			.map(row -> EtfListItem.from(row, matchTypes.get(row.getTicker())))
			.toList();
		return response(items, publishedBaseDate, page, size, matches.size());
	}

	/** 상장 ETF 전체의 종목명·종목코드를 정규화해 검색어와 비교한다. SQL에서는 NFKC를 할 수 없어 서버 코드에서 맞춘다. */
	private List<EtfSearchMatch> match(SearchKeyword keyword) {
		return etfListMapper.findListedSearchTargets()
			.stream()
			.flatMap(target -> keyword.match(target.getName(), target.getTicker())
				.map(type -> new EtfSearchMatch(target.getTicker(), type))
				.stream())
			.toList();
	}

	private static EtfListResponse response(List<EtfListItem> items, LocalDate baseDate, int page, int size,
		long totalCount) {
		long offset = (long)page * size;
		return new EtfListResponse(items, baseDate, new PageInfo(page, size, offset + size < totalCount, totalCount));
	}
}
