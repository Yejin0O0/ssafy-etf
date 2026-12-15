package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.interestetf.InterestEtfMapper;
import com.ssafy.etf.support.DbTest;

/**
 * 더미 ETF 임베딩(dummy-data/R__etf_embedding.sql)으로 dummy 프로필에서 유사도 점수와 관심 ETF 반영 상태를 확인할 수 있다 (MVP-L04·L09,
 * Issue #177).
 * <p>
 * 더미 스크립트를 테스트 트랜잭션 안에서 실행하고, 실제 임베딩 묶음({@link EtfEmbeddingIndex})과 유사도 점수 계산으로 확인한 뒤 롤백한다. 구성종목을 바꿔
 * 입력 텍스트가 달라지면 {@code DummyEmbeddingSqlGenerator}로 임베딩 SQL을 다시 만든다.
 */
@DbTest
class DummyEmbeddingDataTest {
	private static final String MODEL = DummyEmbeddingInputs.MODEL;
	private static final int DIMENSIONS = 1536;
	private static final long MEMBER_ID = 1L;

	@Autowired
	private EtfEmbeddingMapper embeddingMapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;
	private EtfEmbeddingIndex index;
	private InterestEtfMapper interestEtfMapper;
	private SimilarityScoreService similarityScoreService;

	@BeforeEach
	void applyDummyData() {
		jdbc = new JdbcTemplate(dataSource);
		DummyEmbeddingInputs.applyEtfs(dataSource);
		DummyEmbeddingInputs.applyEmbeddings(dataSource);
		index = new EtfEmbeddingIndex(embeddingMapper, MODEL, DIMENSIONS);
		index.reload();
		interestEtfMapper = mock(InterestEtfMapper.class);
		similarityScoreService = new SimilarityScoreService(interestEtfMapper, index);
	}

	@Test
	@DisplayName("서버 시작 때처럼 임베딩을 다시 읽으면 더미 임베딩이 빠짐없이 메모리에 올라간다")
	void loadsDummyEmbeddingsIntoIndex() {
		List<String> stored = jdbc.queryForList("SELECT ticker FROM etf_embedding WHERE ticker LIKE 'D%'",
			String.class);

		assertThat(stored).isNotEmpty();
		assertThat(dummyTickersInIndex()).containsExactlyInAnyOrderElementsOf(stored);
	}

	@Test
	@DisplayName("더미 데이터를 다시 적용해도 임베딩 행이 겹치지 않고 오류가 나지 않는다")
	void reapplyingKeepsSameEmbeddings() {
		String count = "SELECT COUNT(*) FROM etf_embedding WHERE ticker LIKE 'D%'";
		Integer before = jdbc.queryForObject(count, Integer.class);

		DummyEmbeddingInputs.applyEtfs(dataSource);
		DummyEmbeddingInputs.applyEmbeddings(dataSource);

		assertThat(jdbc.queryForObject(count, Integer.class)).isEqualTo(before);
	}

	@Test
	@DisplayName("더미 임베딩의 입력 텍스트와 해시가 지금 더미 구성종목으로 만든 텍스트와 같다")
	void embeddingInputMatchesCurrentHoldings() {
		Map<String, String> expected = DummyEmbeddingInputs.texts(jdbc);
		expected.keySet().removeAll(DummyEmbeddingInputs.WITHOUT_EMBEDDING);

		List<Map<String, Object>> rows = jdbc.queryForList(
			"SELECT ticker, input_text, text_hash, model FROM etf_embedding WHERE ticker LIKE 'D%'");

		assertThat(rows).extracting(row -> row.get("ticker")).as("임베딩을 넣은 더미 ETF")
			.containsExactlyInAnyOrderElementsOf(expected.keySet());
		for (Map<String, Object> row : rows) {
			String ticker = (String)row.get("ticker");
			assertThat(row.get("input_text")).as(ticker + " 입력 텍스트. 바뀌었으면 생성기로 다시 만든다")
				.isEqualTo(expected.get(ticker));
			assertThat(row.get("text_hash")).as(ticker).isEqualTo(EtfEmbeddingText.hash(expected.get(ticker)));
			assertThat(row.get("model")).as(ticker).isEqualTo(MODEL);
		}
	}

	@Test
	@DisplayName("상장 더미 ETF는 임베딩 입력을 입력 누락 없이 스냅샷 이름으로 읽고, 그 텍스트가 저장된 더미 임베딩과 같다")
	void listedDummyEtfsReadSnapshotNames() {
		Map<String, List<String>> names = new LinkedHashMap<>();
		Map<String, String> indexNames = new LinkedHashMap<>();
		embeddingMapper.findSources().stream().filter(source -> source.ticker().startsWith("D")).forEach(source -> {
			assertThat(source.delisted()).as(source.ticker() + " 상장폐지 더미 ETF는 임베딩이 있어 읽지 않는다").isFalse();
			indexNames.put(source.ticker(),
				source.indexNameKrx() == null || source.indexNameKrx().isBlank() ? source.indexNameEtfro()
					: source.indexNameKrx());
			List<String> list = names.computeIfAbsent(source.ticker(), key -> new ArrayList<>());
			if (source.holdingName() != null) {
				list.add(source.holdingName());
			}
		});
		List<String> listed = jdbc.queryForList(
			"SELECT ticker FROM etf WHERE ticker LIKE 'D%' AND listing_status = 'LISTED'", String.class);
		Map<String, String> stored = new LinkedHashMap<>();
		jdbc.query("SELECT ticker, input_text FROM etf_embedding WHERE ticker LIKE 'D%'",
			rs -> {
				stored.put(rs.getString("ticker"), rs.getString("input_text"));
			});

		assertThat(names.keySet()).containsExactlyInAnyOrderElementsOf(listed);
		names.forEach((ticker, holdingNames) -> {
			assertThat(holdingNames).as(ticker + " 입력 누락").isNotEmpty();
			if (stored.containsKey(ticker)) {
				assertThat(EtfEmbeddingText.compose(indexNames.get(ticker), holdingNames)).as(ticker)
					.contains(stored.get(ticker));
			}
		});
	}

	@Test
	@DisplayName("같은 테마 더미 ETF끼리의 유사도 점수가 다른 테마보다 높다")
	void sameThemeEtfsHaveHigherSimilarityScore() {
		// 관심 ETF, 같은 테마 ETF, 다른 테마 ETF들
		assertSameThemeScoresHigher("D00007", "D00011", "D00009", "D00027", "D00008", "D00016");
		assertSameThemeScoresHigher("D00009", "D00028", "D00007", "D00027", "D00008", "D00016");
		assertSameThemeScoresHigher("D00027", "D00026", "D00007", "D00009", "D00008", "D00016");
		assertSameThemeScoresHigher("D00008", "D00012", "D00009", "D00027", "D00016");
	}

	@Test
	@DisplayName("임베딩이 없는 더미 ETF가 있고, 관심 ETF가 그것뿐이면 관심 ETF 반영 대기다")
	void interestEtfWithoutEmbeddingIsPending() {
		assertThat(DummyEmbeddingInputs.WITHOUT_EMBEDDING).allSatisfy(ticker -> {
			assertThat(jdbc.queryForObject("SELECT listing_status FROM etf WHERE ticker = ?", String.class, ticker))
				.as(ticker).isEqualTo("LISTED");
			assertThat(index.snapshot().find(ticker)).as(ticker).isEmpty();
		});
		given(interestEtfMapper.findTickers(MEMBER_ID)).willReturn(List.copyOf(DummyEmbeddingInputs.WITHOUT_EMBEDDING));

		SimilarityScores result = similarityScoreService.calculate(MEMBER_ID, List.of("D00001", "D00007"));

		assertThat(result.status()).isEqualTo(SimilarityStatus.INTEREST_ETF_PENDING);
	}

	@Test
	@DisplayName("임베딩이 없는 더미 ETF는 유사도 점수 후보에서 빠진다")
	void candidateWithoutEmbeddingIsExcluded() {
		given(interestEtfMapper.findTickers(MEMBER_ID)).willReturn(List.of("D00001"));

		SimilarityScores result = similarityScoreService.calculate(MEMBER_ID, List.of("D00002", "D00029", "D00030"));

		assertThat(result.status()).isEqualTo(SimilarityStatus.REFLECTED);
		assertThat(result.scores()).containsOnlyKeys("D00002");
	}

	private void assertSameThemeScoresHigher(String interest, String sameTheme, String... otherThemes) {
		given(interestEtfMapper.findTickers(MEMBER_ID)).willReturn(List.of(interest));
		List<String> candidates = new ArrayList<>(List.of(otherThemes));
		candidates.add(sameTheme);

		Map<String, SimilarityScore> scores = similarityScoreService.calculate(MEMBER_ID, candidates).scores();

		BigDecimal same = scores.get(sameTheme).value();
		for (String other : otherThemes) {
			assertThat(same).as(interest + ": " + sameTheme + " > " + other).isGreaterThan(scores.get(other).value());
		}
	}

	private List<String> dummyTickersInIndex() {
		return index.snapshot().vectors().keySet().stream().filter(ticker -> ticker.startsWith("D")).toList();
	}
}
