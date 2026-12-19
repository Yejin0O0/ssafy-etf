package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 템플릿 소식 저장 (UPD-06, ERD 9절, Issue #350). 종목코드(908xxx)·이름·날짜(2097년)는 가짜 값이다.
 */
@DbTest
@Import({TemplateUpdateWriter.class, TemplateUpdateWriterTest.Config.class})
class TemplateUpdateWriterTest {

	private static final String TICKER = "908101";
	private static final LocalDate DAY = LocalDate.of(2097, 3, 6);

	@Autowired
	private TemplateUpdateWriter writer;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(Instant.parse("2097-03-06T23:30:00Z"));
		}
	}

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		jdbc.update("""
			INSERT INTO etf (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, '가짜 ETF', 'LISTED', ?, ?)
			""", TICKER, LocalDateTime.of(2097, 1, 2, 0, 0), LocalDateTime.of(2097, 1, 2, 0, 0));
	}

	@Test
	@DisplayName("ETF 소식과 기준금리 소식은 템플릿 해설과 함께 EXPLAINED로 저장되고 AI 정리 대상(LLM)이 아니다")
	void savesEtfAndMarketUpdatesWithTemplateExplanation() {
		assertThat(writer.save(etfUpdate("NAME_CHANGE:" + TICKER + ":2097-03-06"))).isTrue();
		assertThat(writer.save(marketUpdate("2097-03-06"))).isTrue();

		Map<String, Object> etf = item(UpdateSource.ETF, "NAME_CHANGE:" + TICKER + ":2097-03-06");
		assertThat(etf).containsEntry("target_kind", "ETF").containsEntry("etf_ticker", TICKER)
			.containsEntry("status", "EXPLAINED");
		assertThat(etf.get("company_id")).isNull();
		assertThat((String)etf.get("payload")).contains("\"before\"");
		Map<String, Object> market = item(UpdateSource.BOK, "2097-03-06");
		assertThat(market).containsEntry("target_kind", "MARKET").containsEntry("status", "EXPLAINED");
		assertThat(market.get("etf_ticker")).isNull();

		List<Map<String, Object>> explanations = jdbc.queryForList("""
			SELECT e.generator, e.model, e.prompt_version, e.check_result,
				JSON_UNQUOTE(JSON_EXTRACT(e.content, '$.summary')) AS summary,
				JSON_LENGTH(e.content, '$.items') AS item_count
			FROM update_explanation e JOIN update_item i ON i.id = e.update_item_id
			WHERE (i.source = 'ETF' AND i.etf_ticker = ?) OR (i.source = 'BOK' AND i.source_key = '2097-03-06')
			""", TICKER);
		assertThat(explanations).hasSize(2).allSatisfy(row -> {
			assertThat(row).containsEntry("generator", "TEMPLATE");
			assertThat(row.get("model")).isNull();
			assertThat(row.get("prompt_version")).isNull();
			assertThat(row.get("check_result")).isNull();
		});
		assertThat(explanations).extracting(row -> row.get("summary"))
			.containsExactlyInAnyOrder("'가짜 ETF'의 이름이 '새 ETF'로 바뀌었어요.", "한국은행이 기준금리를 연 2.50%로 그대로 두었어요.");
	}

	@Test
	@DisplayName("같은 출처 키가 이미 있으면 소식도 해설도 더 넣지 않는다")
	void skipsExistingSourceKey() {
		writer.save(etfUpdate("NAME_CHANGE:" + TICKER + ":2097-03-06"));

		assertThat(writer.save(etfUpdate("NAME_CHANGE:" + TICKER + ":2097-03-06"))).isFalse();

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM update_item WHERE etf_ticker = ?", Integer.class,
			TICKER)).isEqualTo(1);
		assertThat(jdbc.queryForObject("""
			SELECT COUNT(*) FROM update_explanation e JOIN update_item i ON i.id = e.update_item_id
			WHERE i.etf_ticker = ?
			""", Integer.class, TICKER)).isEqualTo(1);
	}

	private TemplateUpdate etfUpdate(String sourceKey) {
		NewUpdateItem item = new NewUpdateItem(UpdateSource.ETF, sourceKey, UpdateType.NAME_CHANGE, "새 ETF 이름 변경", DAY,
			null, "/etf/" + TICKER, UpdateTargetKind.ETF, null, TICKER, null, false,
			"{\"before\": \"가짜 ETF\", \"after\": \"새 ETF\"}", UpdateStatus.EXPLAINED);
		return new TemplateUpdate(item, new TemplateExplanation("'가짜 ETF'의 이름이 '새 ETF'로 바뀌었어요.", List.of(), List.of()));
	}

	private TemplateUpdate marketUpdate(String sourceKey) {
		NewUpdateItem item = new NewUpdateItem(UpdateSource.BOK, sourceKey, UpdateType.BASE_RATE,
			"한국은행 기준금리 동결 (연 2.50%)", DAY, null, BokRateTemplate.BASE_RATE_PAGE, UpdateTargetKind.MARKET, null,
			null, null, false, "{\"decision\": \"HOLD\"}", UpdateStatus.EXPLAINED);
		return new TemplateUpdate(item, new TemplateExplanation("한국은행이 기준금리를 연 2.50%로 그대로 두었어요.",
			List.of(TemplateExplanation.Item.of("결정일: 2097년 3월 6일")), List.of()));
	}

	private Map<String, Object> item(UpdateSource source, String sourceKey) {
		return jdbc.queryForMap("""
			SELECT target_kind, etf_ticker, company_id, status, CAST(payload AS CHAR) AS payload
			FROM update_item WHERE source = ? AND source_key = ?
			""", source.name(), sourceKey);
	}
}
