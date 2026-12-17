package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.recommendation.EmbeddingClient;
import com.ssafy.etf.recommendation.EmbeddingFailedException;
import com.ssafy.etf.recommendation.EtfEmbeddingIndex;
import com.ssafy.etf.recommendation.EtfEmbeddingMapper;
import com.ssafy.etf.recommendation.EtfEmbeddingVector;
import com.ssafy.etf.recommendation.EtfEmbeddingVectorRow;

/**
 * 검색 종류 고르기와 자연어 검색 (MVP-L10, ADR 0036, Issue #310). GMS는 대역으로 바꾼다(BE 컨벤션 8절).
 */
@ExtendWith(OutputCaptureExtension.class)
class EtfSearchServiceTest {

	private static final String MODEL = "text-embedding-3-small";
	private static final double THRESHOLD = 0.5;
	private static final SearchInterpretation SEMICONDUCTOR_DIVIDEND = new SearchInterpretation(SearchIntent.ETF_SEARCH,
		List.of(new SearchCondition(SearchConditionKey.THEME, "반도체"),
			new SearchCondition(SearchConditionKey.DISTRIBUTION_RATE, null)),
		"");

	private EtfListMapper mapper;
	private SearchInterpreter interpreter;
	private EmbeddingClient embeddingClient;
	private EtfEmbeddingMapper embeddingMapper;
	private EtfEmbeddingIndex index;
	private EtfSearchService service;

	@BeforeEach
	void setUp() {
		mapper = mock(EtfListMapper.class);
		interpreter = mock(SearchInterpreter.class);
		embeddingClient = mock(EmbeddingClient.class);
		embeddingMapper = mock(EtfEmbeddingMapper.class);
		given(embeddingMapper.findVectors(MODEL)).willReturn(List.of(
			new EtfEmbeddingVectorRow("S00001", EtfEmbeddingVector.toBytes(new float[] {1f, 0f})),
			new EtfEmbeddingVectorRow("S00002", EtfEmbeddingVector.toBytes(new float[] {0f, 1f}))));
		index = new EtfEmbeddingIndex(embeddingMapper, MODEL, 2);
		index.reload();
		service = new EtfSearchService(mapper, interpreter, embeddingClient, index,
			new EtfSearchProperties("gpt-4.1-mini", THRESHOLD),
			Clock.fixed(Instant.parse("2026-12-17T00:00:00Z"), ZoneOffset.UTC));
		given(mapper.findListedSearchTargets()).willReturn(List.of(target("069500", "KODEX 200"),
			target("091160", "KODEX 반도체"), target("458730", "TIGER 미국배당다우존스")));
		given(mapper.findListedIssuers()).willReturn(List.of("삼성자산운용"));
		given(mapper.findSemanticSearchTargets()).willReturn(List.of(
			semantic("S00001", "[\"반도체\"]", "3.0"), semantic("S00002", "[\"반도체\"]", "5.0"),
			semantic("S00003", "[]", "9.0")));
	}

	@ParameterizedTest
	@ValueSource(strings = {"반도체", "미국 배당", "반도체 ETF", "KODEX 200 ETF"})
	@DisplayName("종목 검색 결과가 있으면 종목 검색으로 끝내고 GMS를 부르지 않는다")
	void nameSearchDoesNotCallGms(String query) {
		EtfSearchResult result = service.search(keyword(query), Set.of(), null);

		assertThat(result.matches()).isNotEmpty().allSatisfy(match -> assertThat(match.getMatchType())
			.isNotEqualTo(SearchMatchType.SEMANTIC));
		assertThat(result.interpretation()).isNull();
		then(interpreter).shouldHaveNoInteractions();
		then(embeddingClient).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("이전 응답의 interpretationKey를 보냈는데 이제 종목 검색에 맞으면 409다. 자연어 검색이 종목 검색으로 바뀐 것을 알린다")
	void nameMatchWithInterpretationKeyIsConflict() {
		assertThatThrownBy(() -> service.search(keyword("반도체"), Set.of(), "abcdef0123456789"))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(EtfErrorCode.ETF_SEARCH_INTERPRETATION_CHANGED));
		then(interpreter).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("종목 검색 결과가 0개면 원문으로 자연어 검색을 하고, 모든 행의 matchType이 SEMANTIC이다")
	void zeroNameMatchesFallsBackToSemantic() {
		given(interpreter.interpret(eq("배당 많이 주는 반도체"), any())).willReturn(SEMICONDUCTOR_DIVIDEND);

		EtfSearchResult result = service.search(keyword("배당 많이 주는 반도체"), Set.of(), null);

		assertThat(result.matches()).extracting(EtfSearchMatch::getTicker).containsExactly("S00002", "S00001");
		assertThat(result.matches()).extracting(EtfSearchMatch::getMatchType).containsOnly(SearchMatchType.SEMANTIC);
		assertThat(result.interpretation().searchIntent()).isEqualTo(SearchIntent.ETF_SEARCH);
		assertThat(result.interpretation().conditions()).isEqualTo(SEMICONDUCTOR_DIVIDEND.conditions());
		assertThat(result.interpretation().hasRemainingMeaning()).isFalse();
		then(interpreter).should().interpret(eq("배당 많이 주는 반도체"), eq(List.of("삼성자산운용")));
		then(embeddingClient).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("남은 검색어가 있으면 그 말로만 임베딩을 만들고 유사도로 줄 세운다")
	void embedsRemainingTextOnly() {
		given(interpreter.interpret(any(), any())).willReturn(new SearchInterpretation(SearchIntent.ETF_SEARCH,
			List.of(new SearchCondition(SearchConditionKey.THEME, "반도체")), "엔비디아 많이 담은"));
		given(embeddingClient.embed("엔비디아 많이 담은")).willReturn(new float[] {0f, 2f});

		EtfSearchResult result = service.search(keyword("엔비디아 많이 담은 반도체"), Set.of(), null);

		assertThat(result.matches()).extracting(EtfSearchMatch::getTicker).containsExactly("S00002", "S00001");
		assertThat(result.interpretation().hasRemainingMeaning()).isTrue();
	}

	@Test
	@DisplayName("searchIntent가 OTHER면 좁히지 않고 그 값을 결과에 담는다")
	void otherIntentDoesNotNarrow() {
		given(interpreter.interpret(any(), any()))
			.willReturn(new SearchInterpretation(SearchIntent.OTHER, List.of(), ""));

		EtfSearchResult result = service.search(keyword("오늘 사도 돼?"), Set.of(), null);

		assertThat(result.matches()).isNull();
		assertThat(result.interpretation().searchIntent()).isEqualTo(SearchIntent.OTHER);
		assertThat(result.interpretation().conditions()).isEmpty();
	}

	@Test
	@DisplayName("같은 검색어의 다음 페이지와 drop 요청은 캐시를 써서 GMS를 다시 부르지 않고, drop은 그 조건만 뺀다")
	void nextPageAndDropReuseInterpretation() {
		given(interpreter.interpret(any(), any())).willReturn(SEMICONDUCTOR_DIVIDEND);
		EtfSearchResult first = service.search(keyword("배당 많이 주는 반도체"), Set.of(), null);
		String key = first.interpretation().interpretationKey();

		EtfSearchResult next = service.search(keyword("배당  많이 주는 반도체"), Set.of(), key);
		EtfSearchResult dropped = service.search(keyword("배당 많이 주는 반도체"),
			Set.of(SearchConditionKey.DISTRIBUTION_RATE), key);

		then(interpreter).should(times(1)).interpret(any(), any());
		assertThat(next.interpretation().interpretationKey()).isEqualTo(key);
		assertThat(dropped.interpretation().interpretationKey()).isEqualTo(key);
		assertThat(dropped.interpretation().conditions())
			.containsExactly(new SearchCondition(SearchConditionKey.THEME, "반도체"));
		// 분배율 정렬을 뺐으니 순자산총액(같음) → 종목코드 순이다
		assertThat(dropped.matches()).extracting(EtfSearchMatch::getTicker).containsExactly("S00001", "S00002");
	}

	@Test
	@DisplayName("보낸 interpretationKey가 서버의 키와 다르면 ETF_SEARCH_INTERPRETATION_CHANGED다")
	void changedInterpretationKeyIsConflict() {
		given(interpreter.interpret(any(), any())).willReturn(SEMICONDUCTOR_DIVIDEND);

		assertThatThrownBy(() -> service.search(keyword("배당 많이 주는 반도체"), Set.of(), "다른해석키"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode())
				.isEqualTo(EtfErrorCode.ETF_SEARCH_INTERPRETATION_CHANGED));
	}

	@Test
	@DisplayName("임베딩 인덱스를 다시 올리면 같은 해석이어도 interpretationKey가 바뀌어 409다")
	void indexReloadChangesKey() {
		given(interpreter.interpret(any(), any())).willReturn(SEMICONDUCTOR_DIVIDEND);
		String key = service.search(keyword("배당 많이 주는 반도체"), Set.of(), null).interpretation().interpretationKey();

		index.reload();

		assertThatThrownBy(() -> service.search(keyword("배당 많이 주는 반도체"), Set.of(), key))
			.isInstanceOf(BusinessException.class);
	}

	@Test
	@DisplayName("조건을 모두 빼면 남은 검색어의 유사도 기준값 이상만 남긴다")
	void dropAllKeepsSimilarityAboveThreshold() {
		given(interpreter.interpret(any(), any())).willReturn(new SearchInterpretation(SearchIntent.ETF_SEARCH,
			List.of(new SearchCondition(SearchConditionKey.THEME, "반도체")), "엔비디아"));
		given(embeddingClient.embed("엔비디아")).willReturn(new float[] {1f, 0f});

		EtfSearchResult result = service.search(keyword("엔비디아 반도체"), Set.of(SearchConditionKey.THEME), null);

		assertThat(result.matches()).extracting(EtfSearchMatch::getTicker).containsExactly("S00001");
		assertThat(result.interpretation().conditions()).isEmpty();
		assertThat(result.interpretation().hasRemainingMeaning()).isTrue();
	}

	@Test
	@DisplayName("조건을 모두 빼고 남은 의미도 없으면 좁히지 않고 hasRemainingMeaning이 거짓이다")
	void dropAllWithoutRemainingMeaningDoesNotNarrow() {
		given(interpreter.interpret(any(), any())).willReturn(SEMICONDUCTOR_DIVIDEND);

		EtfSearchResult result = service.search(keyword("배당 많이 주는 반도체"),
			Set.of(SearchConditionKey.THEME, SearchConditionKey.DISTRIBUTION_RATE), null);

		assertThat(result.matches()).isNull();
		assertThat(result.interpretation().searchIntent()).isEqualTo(SearchIntent.ETF_SEARCH);
		assertThat(result.interpretation().conditions()).isEmpty();
		assertThat(result.interpretation().hasRemainingMeaning()).isFalse();
	}

	@Test
	@DisplayName("GMS LLM이 실패하면 EXTERNAL_SERVICE_ERROR이고, 로그에 검색어 원문을 남기지 않는다")
	void interpreterFailureIsExternalServiceError(CapturedOutput output) {
		given(interpreter.interpret(any(), any())).willThrow(new SearchInterpretationFailedException("시간 초과"));

		assertThatThrownBy(() -> service.search(keyword("배당 많이 주는 반도체"), Set.of(), null))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR);
				assertThat(ex.getMessage()).doesNotContain("배당");
			});
		assertThat(output.getAll()).doesNotContain("배당 많이 주는 반도체");
	}

	@Test
	@DisplayName("GMS 임베딩이 실패해도 EXTERNAL_SERVICE_ERROR이고, 로그에 남은 검색어를 남기지 않는다")
	void embeddingFailureIsExternalServiceError(CapturedOutput output) {
		given(interpreter.interpret(any(), any())).willReturn(new SearchInterpretation(SearchIntent.ETF_SEARCH,
			List.of(), "엔비디아 많이 담은"));
		given(embeddingClient.embed(any())).willThrow(new EmbeddingFailedException("임베딩 API 호출 실패"));

		assertThatThrownBy(() -> service.search(keyword("엔비디아 많이 담은"), Set.of(), null))
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode())
				.isEqualTo(CommonErrorCode.EXTERNAL_SERVICE_ERROR));
		assertThat(output.getAll()).doesNotContain("엔비디아");
	}

	private static SearchKeyword keyword(String raw) {
		return SearchKeyword.from(raw).orElseThrow();
	}

	private static EtfSearchTarget target(String ticker, String name) {
		EtfSearchTarget target = new EtfSearchTarget();
		target.setTicker(ticker);
		target.setName(name);
		return target;
	}

	private static SemanticSearchTargetRow semantic(String ticker, String themes, String distributionRate) {
		return new SemanticSearchTargetRow(ticker, "STOCK", "DOMESTIC", themes, 3, BigDecimal.ONE, null, "삼성자산운용",
			new BigDecimal("0.1"), new BigDecimal(distributionRate), 100L);
	}
}
