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
 * 일반 목록 조회 (MVP-L01·L02)와 검색어로 좁힌 검색 중 목록 (MVP-S01·S02·L10). page/size 페이지네이션과 기준일 확인은 ADR 0013을 따른다.
 * 검색어 처리(종목 검색·자연어 검색)는 GMS를 부를 수 있어 트랜잭션 밖의 {@link EtfSearchService}가 먼저 하고, 이 서비스는 그 결과로 좁혀 읽는다.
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
	 * @param search 검색어 처리 결과. {@code null}이거나 좁히지 않는 결과(자연어 검색의 {@code OTHER} 등)면 전체 목록이고(관련도순은
	 *     순자산총액순), 있으면 맞는 ETF로 좁힌다(검색 중 목록, MVP-S02·L10). 자연어 검색이면 해석을 응답에 담는다
	 * @param baseDate 첫 페이지에서 받은 기준일. 주면 서버 기준일과 같아야 하고, 다르면 기준일 바뀜(409)이다
	 */
	@Transactional(readOnly = true)
	public EtfListResponse list(EtfSearchResult search, EtfListSort sort, int page, int size, LocalDate baseDate) {
		LocalDate publishedBaseDate = etfListMapper.findPublishedBaseDate();
		requireSameBaseDate(baseDate, publishedBaseDate);
		long offset = (long)page * size;
		SearchInterpretationResponse interpretation = search == null ? null : search.interpretation();
		if (search == null || search.matches() == null) {
			long totalCount = etfListMapper.countListed();
			var items = etfListMapper.findPage(sort.withoutKeyword(), offset, size, null)
				.stream()
				.map(EtfListItem::from)
				.toList();
			return response(items, publishedBaseDate, page, size, totalCount, interpretation);
		}
		List<EtfSearchMatch> matches = search.matches();
		if (matches.isEmpty()) {
			return response(List.of(), publishedBaseDate, page, size, 0, interpretation);
		}
		Map<String, SearchMatchType> matchTypes = matches.stream()
			.collect(Collectors.toMap(EtfSearchMatch::getTicker, EtfSearchMatch::getMatchType));
		var items = etfListMapper.findPage(sort, offset, size, matches)
			.stream()
			.map(row -> EtfListItem.from(row, matchTypes.get(row.getTicker())))
			.toList();
		// 검색은 트랜잭션 밖에서 했으므로 개수는 이 트랜잭션에서 다시 센다(그사이 상장폐지된 ETF를 뺀다)
		return response(items, publishedBaseDate, page, size, etfListMapper.countListedIn(matches), interpretation);
	}

	/**
	 * 검색어를 처리하기 전에 기준일을 확인한다. 자연어 검색은 GMS를 부를 수 있어, 기준일이 이미 바뀐 요청이 GMS 실패(502)로 끝나지 않고
	 * 기준일 바뀜(409)을 먼저 받게 한다. {@link #list}도 같은 확인을 트랜잭션 안에서 다시 한다.
	 *
	 * @param baseDate 첫 페이지에서 받은 기준일. {@code null}이면 확인하지 않는다
	 */
	public void checkBaseDate(LocalDate baseDate) {
		if (baseDate != null) {
			requireSameBaseDate(baseDate, etfListMapper.findPublishedBaseDate());
		}
	}

	private static void requireSameBaseDate(LocalDate baseDate, LocalDate publishedBaseDate) {
		if (baseDate != null && !Objects.equals(baseDate, publishedBaseDate)) {
			String server = publishedBaseDate == null ? "아직 공개 전" : publishedBaseDate.toString();
			throw new BusinessException(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED,
				"요청 기준일 " + baseDate + "이 서버 기준일(" + server + ")과 다릅니다.");
		}
	}

	private static EtfListResponse response(List<EtfListItem> items, LocalDate baseDate, int page, int size,
		long totalCount, SearchInterpretationResponse interpretation) {
		long offset = (long)page * size;
		return new EtfListResponse(items, baseDate, new PageInfo(page, size, offset + size < totalCount, totalCount),
			interpretation);
	}
}
