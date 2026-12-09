package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.global.exception.BusinessException;

/**
 * 일반 목록 조회의 페이지 계산과 기준일 확인 (MVP-L01·L02, ADR 0013, Issue #60).
 */
class EtfListServiceTest {

	private static final LocalDate BASE_DATE = LocalDate.parse("2026-12-07");

	private EtfListMapper mapper;
	private EtfListService service;

	@BeforeEach
	void setUp() {
		mapper = mock(EtfListMapper.class);
		service = new EtfListService(mapper);
		given(mapper.findPublishedBaseDate()).willReturn(BASE_DATE);
	}

	@Test
	@DisplayName("page·size로 조회하면 OFFSET = page × size, LIMIT = size로 행을 읽는다")
	void requestsRowsFromPageTimesSize() {
		given(mapper.countListed()).willReturn(100L);

		service.list(EtfListSort.NET_ASSETS_DESC, 3, 20, null);

		then(mapper).should().findPage(EtfListSort.NET_ASSETS_DESC, 60L, 20);
	}

	@Test
	@DisplayName("page 객체에 요청한 번호·크기와 hasNext, totalCount를 담는다")
	void computesHasNextAndTotalCount() {
		given(mapper.countListed()).willReturn(41L);
		given(mapper.findPage(EtfListSort.NET_ASSETS_DESC, 20L, 20)).willReturn(List.of(row("D00021")));
		given(mapper.findPage(EtfListSort.NET_ASSETS_DESC, 40L, 20)).willReturn(List.of(row("D00041")));

		EtfListResponse middle = service.list(EtfListSort.NET_ASSETS_DESC, 1, 20, null);
		EtfListResponse last = service.list(EtfListSort.NET_ASSETS_DESC, 2, 20, BASE_DATE);

		assertThat(middle.page().number()).isEqualTo(1);
		assertThat(middle.page().size()).isEqualTo(20);
		assertThat(middle.page().hasNext()).isTrue();
		assertThat(middle.page().totalCount()).isEqualTo(41L);
		assertThat(last.page().hasNext()).isFalse();
		assertThat(last.items()).extracting(EtfListItem::ticker).containsExactly("D00041");
	}

	@Test
	@DisplayName("총 개수가 정확히 페이지 끝에서 끝나면 hasNext는 거짓이다")
	void hasNextFalseAtExactEnd() {
		given(mapper.countListed()).willReturn(40L);

		assertThat(service.list(EtfListSort.NET_ASSETS_DESC, 1, 20, null).page().hasNext()).isFalse();
	}

	@Test
	@DisplayName("응답에 공개 종가 기준일을 담는다")
	void returnsPublishedBaseDate() {
		assertThat(service.list(EtfListSort.NET_ASSETS_DESC, 0, 20, null).baseDate()).isEqualTo(BASE_DATE);
	}

	@Test
	@DisplayName("요청 기준일이 서버 기준일과 같으면 항목을 준다")
	void acceptsSameBaseDate() {
		given(mapper.countListed()).willReturn(1L);
		given(mapper.findPage(EtfListSort.NET_ASSETS_DESC, 0L, 20)).willReturn(List.of(row("D00001")));

		assertThat(service.list(EtfListSort.NET_ASSETS_DESC, 0, 20, BASE_DATE).items()).hasSize(1);
	}

	@Test
	@DisplayName("요청 기준일이 서버 기준일과 다르면 항목을 읽지 않고 ETF_LIST_BASE_DATE_CHANGED를 던진다")
	void rejectsChangedBaseDate() {
		assertThatThrownBy(() -> service.list(EtfListSort.NET_ASSETS_DESC, 1, 20, LocalDate.parse("2026-12-04")))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException)ex).getErrorCode())
			.isEqualTo(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED);
		then(mapper).should(never()).findPage(any(), anyLong(), anyInt());
	}

	@Test
	@DisplayName("공개 기준일이 아직 없는데 기준일을 보내면 기준일 바뀜이다")
	void rejectsBaseDateBeforePublish() {
		given(mapper.findPublishedBaseDate()).willReturn(null);

		assertThatThrownBy(() -> service.list(EtfListSort.NET_ASSETS_DESC, 1, 20, BASE_DATE))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException)ex).getErrorCode())
			.isEqualTo(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED);
	}

	@Test
	@DisplayName("모든 정렬의 sort 파라미터 값은 컨트롤러 검증 패턴을 통과하고 같은 정렬로 돌아온다")
	void everySortMatchesParamPattern() {
		for (EtfListSort sort : EtfListSort.values()) {
			assertThat(sort.getParam()).matches(EtfListSort.PARAM_PATTERN);
			assertThat(EtfListSort.fromParam(sort.getParam())).isEqualTo(sort);
		}
	}

	@Test
	@DisplayName("sort 파라미터는 순자산총액순·총보수 낮은 순·등락률 높은 순·거래대금순 네 가지다")
	void supportsFourSorts() {
		assertThat(EtfListSort.fromParam("netAssets,desc")).isEqualTo(EtfListSort.NET_ASSETS_DESC);
		assertThat(EtfListSort.fromParam("totalFee,asc")).isEqualTo(EtfListSort.TOTAL_FEE_ASC);
		assertThat(EtfListSort.fromParam("changeRate,desc")).isEqualTo(EtfListSort.CHANGE_RATE_DESC);
		assertThat(EtfListSort.fromParam("tradeValue,desc")).isEqualTo(EtfListSort.TRADE_VALUE_DESC);
		assertThat(EtfListSort.values()).hasSize(4);
	}

	@Test
	@DisplayName("기본 정렬 값은 검증 패턴을 통과하고 순자산총액순이다")
	void defaultSortMatchesParamPattern() {
		assertThat(EtfListSort.DEFAULT_PARAM).matches(EtfListSort.PARAM_PATTERN);
		assertThat(EtfListSort.fromParam(EtfListSort.DEFAULT_PARAM)).isEqualTo(EtfListSort.NET_ASSETS_DESC);
	}

	@Test
	@DisplayName("행에 거래대금(원)을 담고, 종가 미갱신 행은 거래대금을 비운다")
	void returnsTradeValueAndBlanksItWhenStale() {
		EtfListRow fresh = row("D00001");
		fresh.setTradeValue(188_500_000_000L);
		fresh.setStale(false);
		EtfListRow stale = row("D00002");
		stale.setTradeValue(5_000L);
		stale.setStale(true);
		given(mapper.countListed()).willReturn(2L);
		given(mapper.findPage(EtfListSort.TRADE_VALUE_DESC, 0L, 20)).willReturn(List.of(fresh, stale));

		assertThat(service.list(EtfListSort.TRADE_VALUE_DESC, 0, 20, null).items()).extracting(EtfListItem::tradeValue)
			.containsExactly(188_500_000_000L, null);
	}

	private static EtfListRow row(String ticker) {
		EtfListRow row = new EtfListRow();
		row.setTicker(ticker);
		row.setName("테스트" + ticker);
		return row;
	}
}
