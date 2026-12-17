package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.recommendation.EmbeddingClient;
import com.ssafy.etf.recommendation.EtfEmbeddingIndex;

/**
 * 자연어 검색 표본 검색어 10개의 품질 확인 (MVP-L10 보충 외부 전송과 품질 확인, Issue #310).
 * <p>
 * 실제 GMS를 부르므로 기본 테스트(CI 포함)에서는 건너뛴다(BE 컨벤션 8절). 시스템 속성 {@code gms.live-test=true}로 실행을 고른다.
 * 프로필의 DB(로컬 {@code etf} 또는 더미 {@code etf_dummy})와 {@code backend/.env}의 GMS 설정을 쓴다. 작업 폴더는 {@code backend/}다.
 * <pre>
 * 실제 데이터: .\mvnw.cmd test -Dtest=NaturalLanguageSearchSampleTest -Dgms.live-test=true -Dspring.profiles.active=local
 * 더미 데이터: .\mvnw.cmd test -Dtest=NaturalLanguageSearchSampleTest -Dgms.live-test=true -Dspring.profiles.active=dummy
 * </pre>
 * 유사도 기준값을 정하는 {@link #similarityDistribution(String)}은 순위별 유사도만 출력하고 종목·이름은 출력하지 않는다.
 * 구성종목(엔비디아)처럼 실제 데이터에만 있는 기준은 그 데이터가 없으면 건너뛴다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfSystemProperty(named = "gms.live-test", matches = "true")
class NaturalLanguageSearchSampleTest {

	@Autowired
	private EtfSearchService searchService;
	@Autowired
	private EtfListMapper mapper;
	@Autowired
	private EtfEmbeddingIndex index;
	@Autowired
	private EmbeddingClient embeddingClient;
	@Autowired
	private EtfSearchProperties properties;
	@Autowired
	private JdbcTemplate jdbc;

	private Map<String, SemanticSearchTargetRow> targets;

	@BeforeEach
	void setUp() {
		index.reload();
		targets = mapper.findSemanticSearchTargets().stream()
			.collect(Collectors.toMap(SemanticSearchTargetRow::ticker, Function.identity()));
	}

	@ParameterizedTest
	@ValueSource(strings = {"배당 많이 주는 반도체", "수수료 싼 미국 S&P500", "안전한 채권 ETF"})
	@DisplayName("검색창 예시는 ETF를 찾는 검색이고 결과가 1개 이상이다. \"엔비디아 많이 담은 ETF\"는 아래에서 본다")
	void placeholderExamplesHaveResults(String query) {
		EtfSearchResult result = search(query);

		assertThat(result.interpretation()).as("종목 검색이 아니라 자연어 검색이다").isNotNull();
		assertThat(result.interpretation().searchIntent()).isEqualTo(SearchIntent.ETF_SEARCH);
		assertThat(result.matches()).isNotEmpty();
	}

	@Test
	@DisplayName("\"배당 많이 주는 반도체\"는 반도체 테마와 분배율 정렬로 해석되고, 상위 결과가 모두 반도체 테마이며 분배율 내림차순이다")
	void dividendSemiconductor() {
		EtfSearchResult result = search("배당 많이 주는 반도체");

		assertThat(result.interpretation().conditions()).contains(
			new SearchCondition(SearchConditionKey.THEME, "반도체"),
			new SearchCondition(SearchConditionKey.DISTRIBUTION_RATE, null));
		List<SemanticSearchTargetRow> top = top(result, 5);
		assertThat(top).allSatisfy(row -> assertThat(row.themes()).contains("반도체"));
		assertThat(top).extracting(SemanticSearchTargetRow::distributionRate)
			.isSortedAccordingTo(Comparator.nullsLast(Comparator.<BigDecimal>reverseOrder()));
	}

	@Test
	@DisplayName("\"엔비디아 많이 담은 ETF\"는 남은 의미가 있고, 상위 5개 중 3개 이상이 상위 10 구성종목에 엔비디아를 담는다")
	void nvidiaHolders() {
		Set<String> holders = Set.copyOf(jdbc.queryForList("SELECT DISTINCT ticker FROM etf_holding "
			+ "WHERE holding_rank <= 10 AND (name_ko LIKE '%엔비디아%' OR name LIKE '%NVIDIA%')", String.class));

		EtfSearchResult result = search("엔비디아 많이 담은 ETF");

		assertThat(result.interpretation().hasRemainingMeaning()).isTrue();
		Assumptions.assumeTrue(holders.size() >= 3, "엔비디아를 담은 ETF가 있는 실제 데이터에서만 확인한다");
		assertThat(result.matches()).isNotEmpty();
		assertThat(result.matches().stream().limit(5).filter(match -> holders.contains(match.getTicker())).count())
			.isGreaterThanOrEqualTo(3);
	}

	@ParameterizedTest
	@ValueSource(strings = {"ETF가 뭐야?", "오늘 사도 돼?"})
	@DisplayName("ETF를 찾지 않는 입력은 searchIntent가 OTHER이고 좁히지 않는다")
	void otherIntent(String query) {
		EtfSearchResult result = search(query);

		assertThat(result.interpretation().searchIntent()).isEqualTo(SearchIntent.OTHER);
		assertThat(result.matches()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {"반도체 위주 ETF", "배당 많이 주는 반도체가 뭐야?", "semiconductor ETF"})
	@DisplayName("서술형·질문형·영문 검색어도 반도체 테마로 해석한다")
	void semiconductorVariants(String query) {
		EtfSearchResult result = search(query);

		assertThat(result.interpretation().searchIntent()).isEqualTo(SearchIntent.ETF_SEARCH);
		assertThat(result.interpretation().conditions()).contains(new SearchCondition(SearchConditionKey.THEME, "반도체"));
	}

	@Test
	@DisplayName("\"안전한 채권 ETF\"는 채권 자산 유형과 위험 수준 조건으로 해석한다")
	void safeBond() {
		EtfSearchResult result = search("안전한 채권 ETF");

		assertThat(result.interpretation().conditions())
			.contains(new SearchCondition(SearchConditionKey.ASSET_CLASS, "BOND"))
			.anySatisfy(condition -> assertThat(condition.key()).isEqualTo(SearchConditionKey.RISK_LEVEL));
	}

	@Test
	@DisplayName("한글 표기 브랜드명(\"코덱스 200\")도 오류 없이 ETF를 찾는 검색으로 처리한다")
	void koreanBrandName() {
		assertThat(search("코덱스 200").interpretation().searchIntent()).isEqualTo(SearchIntent.ETF_SEARCH);
	}

	@ParameterizedTest
	@ValueSource(strings = {"엔비디아 많이 담은", "메모리 반도체 장비", "클라우드 데이터센터", "금리 오르면 좋은", "고배당 은행"})
	@DisplayName("유사도 기준값을 정하려고 남은 검색어와 ETF 임베딩의 유사도 분포를 순위별로 출력한다 (종목·이름은 출력하지 않는다)")
	void similarityDistribution(String remainingText) {
		float[] query = EtfEmbeddingIndex.normalize(embeddingClient.embed(remainingText));
		EtfEmbeddingIndex.Snapshot snapshot = index.snapshot();
		List<Double> scores = targets.keySet().stream()
			.map(ticker -> snapshot.similarity(ticker, query))
			.filter(OptionalDouble::isPresent)
			.map(OptionalDouble::getAsDouble)
			.sorted(Comparator.reverseOrder())
			.toList();
		long kept = scores.stream().filter(score -> score >= properties.similarityThreshold()).count();

		System.out.printf("[유사도] %s: 기준값 %.2f 이상 %d/%d, 상위 %s%n", remainingText,
			properties.similarityThreshold(), kept, scores.size(), scores.stream().limit(15)
				.map(score -> String.format("%.3f", score)).toList());
		assertThat(scores).isNotEmpty();
	}

	private EtfSearchResult search(String query) {
		return searchService.search(SearchKeyword.from(query).orElseThrow(), Set.of(), null);
	}

	private List<SemanticSearchTargetRow> top(EtfSearchResult result, int size) {
		return result.matches().stream().limit(size).map(match -> targets.get(match.getTicker()))
			.filter(Objects::nonNull).toList();
	}
}
