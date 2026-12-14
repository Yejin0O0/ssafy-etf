package com.ssafy.etf.recommendation;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.sql.DataSource;

import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.global.config.DummyEtfScript;

/**
 * 더미 ETF 임베딩(dummy-data/R__etf_embedding.sql)의 입력과 규칙 (Issue #177). 생성기와 확인 테스트가 함께 쓴다.
 */
final class DummyEmbeddingInputs {

	static final Path EMBEDDING_SCRIPT = Path.of("dummy-data", "R__etf_embedding.sql");

	/** 임베딩을 처음 만든 공개 기준일(2026-12-07)을 재현한다. */
	private static final Instant ETF_SEED_TIME = LocalDateTime.parse("2026-12-08T14:00")
		.atZone(TradingCalendar.KOREA).toInstant();

	/** 더미 임베딩 모델. 설정 기본값과 같다 */
	static final String MODEL = "text-embedding-3-small";

	/** 관심 ETF 반영 대기와 후보 제외를 화면에서 확인하려고 임베딩을 일부러 비워 두는 더미 ETF */
	static final Set<String> WITHOUT_EMBEDDING = Set.of("D00029", "D00030");

	private DummyEmbeddingInputs() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * 더미 ETF마다 지금 상위 10종목 스냅샷으로 만든 임베딩 입력 텍스트. 임베딩 생성 배치({@link EtfEmbeddingService})와 같게 기초지수명(KRX, 없으면
	 * ETFro)과 ETFro 마지막 성공일 스냅샷에서 현금·파생을 뺀 구성종목명을 순위대로 쓴다. 상장폐지 ETF도 넣는다(마지막 임베딩이 남아 있는 경우). 더미
	 * 스냅샷은 ETFro 마지막 성공일 하루치뿐이라 상장폐지 ETF의 '공개 기준일 이하 가장 최근 스냅샷'과 같다. 종목코드 순이다.
	 */
	static Map<String, String> texts(JdbcTemplate jdbc) {
		Map<String, String> indexNames = new LinkedHashMap<>();
		Map<String, List<String>> holdings = new LinkedHashMap<>();
		jdbc.query("SELECT e.ticker, COALESCE(NULLIF(TRIM(e.index_name_krx), ''), e.index_name_etfro) AS index_name, "
			+ "s.name AS holding_name FROM etf e "
			+ "LEFT JOIN etf_holding_top10_snapshot s ON s.ticker = e.ticker "
			+ "AND s.base_date = e.etfro_last_success_date "
			+ "AND s.code IS NOT NULL AND TRIM(s.code) <> '' AND s.name NOT LIKE '%현금%' "
			+ "WHERE e.ticker LIKE 'D%' ORDER BY e.ticker, s.holding_rank", rs -> {
				String ticker = rs.getString("ticker");
				indexNames.put(ticker, rs.getString("index_name"));
				List<String> names = holdings.computeIfAbsent(ticker, key -> new ArrayList<>());
				if (rs.getString("holding_name") != null) {
					names.add(rs.getString("holding_name"));
				}
			});
		Map<String, String> texts = new LinkedHashMap<>();
		indexNames.forEach((ticker, indexName) -> EtfEmbeddingText.compose(indexName, holdings.get(ticker))
			.ifPresent(text -> texts.put(ticker, text)));
		return texts;
	}

	static void applyEtfs(DataSource dataSource) {
		DummyEtfScript.apply(dataSource, new TradingCalendar(List.of()), ETF_SEED_TIME);
	}

	static void applyEmbeddings(DataSource dataSource) {
		ResourceDatabasePopulator populator = new ResourceDatabasePopulator(new FileSystemResource(EMBEDDING_SCRIPT));
		populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
		DatabasePopulatorUtils.execute(populator, dataSource);
	}
}
