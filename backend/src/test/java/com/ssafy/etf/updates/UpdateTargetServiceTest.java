package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 대상 판정과 목록 재수신 (data-pipeline.md '수집 범위와 이어 받기', Issue #346). 값은 모두 가짜다.
 */
class UpdateTargetServiceTest {

	private final FakeUpdateCompanyMapper companies = new FakeUpdateCompanyMapper();
	private final List<UpdateHoldingRow> holdings = new ArrayList<>();
	private final FakeDirectory directory = new FakeDirectory();
	private UpdateTargetService service;

	@BeforeEach
	void setUp() {
		UpdateHoldingMapper holdingMapper = new UpdateHoldingMapper() {
			@Override
			public List<UpdateHoldingRow> findListedHoldings() {
				return holdings;
			}

			@Override
			public List<String> findEtfTickers() {
				return List.of("069500");
			}
		};
		Clock clock = Clock.fixed(Instant.parse("2026-12-18T22:00:00Z"), ZoneOffset.UTC);
		UpdateCompanyDirectoryService directoryService = new UpdateCompanyDirectoryService(directory, companies,
			clock);
		service = new UpdateTargetService(holdingMapper, companies, directoryService);
	}

	@Test
	@DisplayName("5% 이상인 연결된 기업만 대상이 되고, 새로 대상이 되면 거슬러 받기 플래그가 켜진다")
	void marksTargetsAndBackfill() {
		companies.put(CompanyMarket.KR, "100000", "00000001", null, false, false);
		companies.put(CompanyMarket.KR, "200000", "00000002", null, false, false);
		holdings.add(row("E1", "100000", "6.0"));
		holdings.add(row("E1", "200000", "4.9"));

		service.judge(CompanyMarket.KR, true);

		assertThat(companies.find(CompanyMarket.KR, "100000")).hasValueSatisfying(company -> {
			assertThat(company.isTarget()).isTrue();
			assertThat(company.needsBackfill()).isTrue();
		});
		assertThat(companies.find(CompanyMarket.KR, "200000").orElseThrow().isTarget()).isFalse();
		assertThat(directory.fetchCount).isZero();
	}

	@Test
	@DisplayName("이미 대상인 기업은 다시 판정해도 거슬러 받기 플래그를 켜지 않고, 대상에서 빠지면 행은 남기고 플래그만 끈다")
	void keepsExistingTargetsAndDropsLeaving() {
		companies.put(CompanyMarket.KR, "100000", "00000001", null, true, false);
		companies.put(CompanyMarket.KR, "200000", "00000002", null, true, true);
		holdings.add(row("E1", "100000", "6.0"));

		service.judge(CompanyMarket.KR, true);

		assertThat(companies.find(CompanyMarket.KR, "100000").orElseThrow().needsBackfill()).isFalse();
		assertThat(companies.find(CompanyMarket.KR, "200000")).hasValueSatisfying(company -> {
			assertThat(company.isTarget()).isFalse();
			assertThat(company.needsBackfill()).isFalse();
		});
	}

	@Test
	@DisplayName("연결 행이 없는 후보가 있으면 목록을 한 번 다시 받아 잇고 대상으로 판정한다(본주 3% + 우선주 3% 포함)")
	void refetchesDirectoryForMissingCandidate() {
		holdings.add(row("E1", "300000", "3.0"));
		holdings.add(row("E1", "300005", "3.0"));
		directory.entries.add(new UpdateCompanyEntry(CompanyMarket.KR, "300000", "00000003", null, "가짜 신규 기업"));

		service.judge(CompanyMarket.KR, true);

		assertThat(directory.fetchCount).isEqualTo(1);
		assertThat(companies.find(CompanyMarket.KR, "300000")).hasValueSatisfying(company -> {
			assertThat(company.isTarget()).isTrue();
			assertThat(company.needsBackfill()).isTrue();
		});
	}

	@Test
	@DisplayName("다시 받아도 없는 후보는 대상이 아니고, 재수신은 실행마다 한 번이며 같은 날 뒤 실행도 다시 받는다")
	void refetchesOncePerRun() {
		holdings.add(row("E1", "400000", "9.0"));

		service.judge(CompanyMarket.KR, true);
		assertThat(directory.fetchCount).isEqualTo(1);
		assertThat(companies.find(CompanyMarket.KR, "400000")).isEmpty();

		service.judge(CompanyMarket.KR, true);
		assertThat(directory.fetchCount).isEqualTo(2);
	}

	@Test
	@DisplayName("ETF가 담은 ETF는 후보에서 미리 걸러 목록을 다시 받지 않는다")
	void excludedRowsDoNotTriggerRefetch() {
		holdings.add(row("E1", "069500", "20.0"));

		service.judge(CompanyMarket.KR, true);

		assertThat(directory.fetchCount).isZero();
	}

	@Test
	@DisplayName("동기화 작업처럼 재수신을 끄면 목록을 받지 않는다. 다른 시장의 플래그는 건드리지 않는다")
	void judgesOnlyGivenMarketWithoutRefetch() {
		companies.put(CompanyMarket.US, "AAA", null, "1", true, true);
		holdings.add(row("E1", "500000", "9.0"));

		service.judge(CompanyMarket.KR, false);

		assertThat(directory.fetchCount).isZero();
		assertThat(companies.find(CompanyMarket.US, "AAA").orElseThrow().needsBackfill()).isTrue();
	}

	@Test
	@DisplayName("미국은 같은 CIK의 티커(주식 종류만 다른 것)를 한 기업으로 더한다. 3% + 2.5%면 두 티커 모두 대상이다")
	void sumsUsShareClassesByCik() {
		companies.put(CompanyMarket.US, "AAAA", null, "1000001", false, false);
		companies.put(CompanyMarket.US, "AAAB", null, "1000001", false, false);
		companies.put(CompanyMarket.US, "BBB", null, "1000002", false, false);
		holdings.add(new UpdateHoldingRow("E1", "AAAA", "해외(나스닥)", new BigDecimal("3.0")));
		holdings.add(new UpdateHoldingRow("E1", "AAAB", "해외(나스닥)", new BigDecimal("2.5")));
		holdings.add(new UpdateHoldingRow("E1", "BBB", "해외(뉴욕)", new BigDecimal("4.9")));

		assertThat(service.judge(CompanyMarket.US, true)).isEqualTo(2);

		assertThat(companies.find(CompanyMarket.US, "AAAA").orElseThrow().isTarget()).isTrue();
		assertThat(companies.find(CompanyMarket.US, "AAAB").orElseThrow().isTarget()).isTrue();
		assertThat(companies.find(CompanyMarket.US, "BBB").orElseThrow().isTarget()).isFalse();
	}

	@Test
	@DisplayName("연결 행이 없는 미국 티커 둘이 각각 3%여도 목록을 다시 받아 같은 CIK면 더해 대상으로 판정한다")
	void refetchesForUnlinkedUsShareClasses() {
		holdings.add(new UpdateHoldingRow("E1", "CCCA", "해외(나스닥)", new BigDecimal("3.0")));
		holdings.add(new UpdateHoldingRow("E1", "CCCB", "해외(나스닥)", new BigDecimal("3.0")));
		directory.entries.add(new UpdateCompanyEntry(CompanyMarket.US, "CCCA", null, "1000003", "Fake C Inc."));
		directory.entries.add(new UpdateCompanyEntry(CompanyMarket.US, "CCCB", null, "1000003", "Fake C Inc."));

		assertThat(service.judge(CompanyMarket.US, true)).isEqualTo(2);

		assertThat(directory.fetchCount).isEqualTo(1);
		assertThat(companies.find(CompanyMarket.US, "CCCA").orElseThrow().isTarget()).isTrue();
	}

	@Test
	@DisplayName("연결된 미국 기업 4.9%만 있고 연결 안 된 티커가 없으면 목록을 다시 받지 않고 대상도 아니다")
	void linkedUsBelowThresholdDoesNotRefetch() {
		companies.put(CompanyMarket.US, "BBB", null, "1000002", false, false);
		holdings.add(new UpdateHoldingRow("E1", "BBB", "해외(뉴욕)", new BigDecimal("4.9")));

		assertThat(service.judge(CompanyMarket.US, true)).isZero();

		assertThat(directory.fetchCount).isZero();
	}

	@Test
	@DisplayName("국내 기업 비중은 미국 목록 재수신 판단에 더하지 않는다. 연결 안 된 미국 티커 0.1%만 있으면 다시 받지 않는다")
	void domesticWeightDoesNotTriggerUsRefetch() {
		companies.put(CompanyMarket.KR, "100000", "00000001", null, true, false);
		holdings.add(row("E1", "100000", "6.0"));
		holdings.add(new UpdateHoldingRow("E1", "DDD", "해외(나스닥)", new BigDecimal("0.1")));

		service.judge(CompanyMarket.US, true);

		assertThat(directory.fetchCount).isZero();
	}

	private static UpdateHoldingRow row(String etf, String code, String weight) {
		return new UpdateHoldingRow(etf, code, "코스피", new BigDecimal(weight));
	}

	private static final class FakeDirectory implements UpdateCompanyDirectory {

		private final List<UpdateCompanyEntry> entries = new ArrayList<>();
		private int fetchCount;

		@Override
		public List<UpdateCompanyEntry> fetch(CompanyMarket market) {
			fetchCount++;
			return entries.stream().filter(entry -> entry.market() == market).toList();
		}
	}
}
