package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 기업 연결표와 대상 판정용 구성종목 SQL (ERD 9절, Issue #346). 종목코드·고유번호·비중은 가짜 값이다.
 */
@DbTest
class UpdateCompanyMapperTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2097, 1, 5, 0, 0);
	private static final java.util.Set<String> TEST_KEYS = java.util.Set.of("900000", "900010", "ZZZZ");

	@Autowired
	private UpdateCompanyMapper companyMapper;
	@Autowired
	private UpdateHoldingMapper holdingMapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("upsert는 같은 (시장, 키)를 한 행으로 두고, 이름·식별자만 바꾸며 대상·거슬러 받기 플래그는 남긴다")
	void upsertKeepsFlags() {
		companyMapper.upsertAll(List.of(kr("900000", "99000001", "가짜 기업")), NOW);
		long id = byKey(companyMapper.findByMarket(CompanyMarket.KR), "900000").id();
		companyMapper.updateFlags(List.of(id), true, true);

		companyMapper.upsertAll(List.of(kr("900000", "99000009", "가짜 기업 새 이름")), NOW.plusDays(7));

		assertThat(companyMapper.findByMarket(CompanyMarket.KR)).filteredOn(row -> row.companyKey().equals("900000"))
			.singleElement().satisfies(company -> {
				assertThat(company.id()).isEqualTo(id);
				assertThat(company.corpCode()).isEqualTo("99000009");
				assertThat(company.name()).isEqualTo("가짜 기업 새 이름");
				assertThat(company.isTarget()).isTrue();
				assertThat(company.needsBackfill()).isTrue();
			});
	}

	@Test
	@DisplayName("대상·거슬러 받기 조회는 그 시장의 플래그가 켜진 행만 읽고, 시장별 끄기는 다른 시장을 건드리지 않는다")
	void flagsByMarket() {
		companyMapper.upsertAll(List.of(kr("900000", "99000001", "가"), kr("900010", "99000002", "나"),
			new UpdateCompanyEntry(CompanyMarket.US, "ZZZZ", null, "9999999", "다")), NOW);
		List<UpdateCompany> rows = companyMapper.findByMarket(CompanyMarket.KR);
		companyMapper.updateFlags(List.of(byKey(rows, "900000").id()), true, true);
		companyMapper.updateFlags(List.of(byKey(rows, "900010").id()), true, false);
		long usId = byKey(companyMapper.findByMarket(CompanyMarket.US), "ZZZZ").id();
		companyMapper.updateFlags(List.of(usId), true, true);

		assertThat(mine(companyMapper.findTargets(CompanyMarket.KR))).hasSize(2);
		assertThat(mine(companyMapper.findBackfillTargets(CompanyMarket.KR))).extracting(UpdateCompany::companyKey)
			.containsExactly("900000");

		companyMapper.clearBackfillByMarket(CompanyMarket.KR);

		assertThat(mine(companyMapper.findBackfillTargets(CompanyMarket.KR))).isEmpty();
		assertThat(mine(companyMapper.findBackfillTargets(CompanyMarket.US))).hasSize(1);
		companyMapper.clearBackfill(usId);
		assertThat(mine(companyMapper.findBackfillTargets(CompanyMarket.US))).isEmpty();
	}

	@Test
	@DisplayName("대상 판정용 구성종목은 상장 중인 ETF의 현금·파생이 아닌 행만 읽는다")
	void readsListedNonCashHoldings() {
		insertEtf("Q00001", "LISTED");
		insertEtf("Q00002", "DELISTED");
		insertHolding("Q00001", 1, "900000", "코스피", "6.5", false);
		insertHolding("Q00001", 2, "CASH00", null, "1.0", true);
		insertHolding("Q00002", 1, "900010", "코스피", "9.0", false);

		assertThat(holdingMapper.findListedHoldings()).filteredOn(row -> row.etfTicker().startsWith("Q0000"))
			.containsExactly(new UpdateHoldingRow("Q00001", "900000", "코스피", new BigDecimal("6.500000")));
		assertThat(holdingMapper.findEtfTickers()).contains("Q00001", "Q00002");
	}

	/** 이 테스트가 넣은 행만. TEST_DB=local이면 개발 DB의 기존 행이 함께 읽힌다 */
	private static List<UpdateCompany> mine(List<UpdateCompany> rows) {
		return rows.stream().filter(row -> TEST_KEYS.contains(row.companyKey())).toList();
	}

	/** 정렬 조건이 없는 조회에서 위치 대신 키로 이 테스트의 행을 찾는다 */
	private static UpdateCompany byKey(List<UpdateCompany> rows, String key) {
		return rows.stream().filter(row -> row.companyKey().equals(key)).findFirst().orElseThrow();
	}

	private static UpdateCompanyEntry kr(String key, String corpCode, String name) {
		return new UpdateCompanyEntry(CompanyMarket.KR, key, corpCode, null, name);
	}

	private void insertEtf(String ticker, String status) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "테스트" + ticker, status, NOW, NOW);
	}

	private void insertHolding(String ticker, int rank, String code, String market, String weight, boolean cash) {
		jdbc.update("""
			INSERT INTO etf_holding (ticker, holding_rank, name, code, market, weight, is_cash_or_derivative)
			VALUES (?, ?, ?, ?, ?, ?, ?)
			""", ticker, rank, "가짜 종목", code, market, new BigDecimal(weight), cash);
	}
}
