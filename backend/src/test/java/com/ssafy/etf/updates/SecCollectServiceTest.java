package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchStatus;
import com.ssafy.etf.support.MutableClock;

/**
 * SEC 공시 수집 흐름 (data-pipeline.md 'ETF 소식 수집', Issue #346). 기업·공시·원문은 모두 가짜다.
 * 지금은 2026-12-18 12:00(한국 시각)이다.
 */
class SecCollectServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);
	private static final String CIK = "1000001";

	private final FakeUpdateCompanyMapper companies = new FakeUpdateCompanyMapper();
	private final FakeUpdateItemMapper items = new FakeUpdateItemMapper();
	private final FakeUpdateSourceStateMapper states = new FakeUpdateSourceStateMapper();
	private final FakeSecClient sec = new FakeSecClient();
	private final List<UpdateHoldingRow> holdings = new ArrayList<>();
	private final MutableClock clock = new MutableClock(Instant.parse("2026-12-18T03:00:00Z"));
	private SecCollectService service;

	@BeforeEach
	void setUp() {
		UpdateHoldingMapper holdingMapper = new UpdateHoldingMapper() {
			@Override
			public List<UpdateHoldingRow> findListedHoldings() {
				return holdings;
			}

			@Override
			public List<String> findEtfTickers() {
				return List.of();
			}
		};
		UpdateTargetService targetService = new UpdateTargetService(holdingMapper, companies,
			new UpdateCompanyDirectoryService(market -> List.of(), companies, clock));
		UpdateCaller caller = new UpdateCaller("SEC", Duration.ZERO, Duration.ZERO, Duration::isZero);
		service = new SecCollectService(sec, caller, targetService, companies, items,
			new UpdateItemWriter(items, clock), states, new UpdateCollectCompletion(companies, states), clock);
		companies.put(CompanyMarket.US, "AAA", null, CIK, true, false);
		holdings.add(new UpdateHoldingRow("E1", "AAA", "해외(나스닥)", new BigDecimal("8.0")));
		states.upsert(UpdateSource.SEC, LocalDateTime.of(2026, 12, 15, 0, 0), TODAY.minusDays(3));
	}

	@Test
	@DisplayName("8-K 2.02·2.01·1.03 밖의 공시는 저장하지 않는다")
	void keepsOnlyReceivedItems() {
		sec.filings.put(CIK, List.of(filing("0001000001-26-000001", "8-K", "5.02,9.01", "2026-12-17T01:00:00Z"),
			filing("0001000001-26-000002", "10-Q", "", "2026-12-17T01:00:00Z"),
			filing("0001000001-26-000003", "8-K", "2.01,9.01", "2026-12-17T01:00:00Z"),
			filing("0001000001-26-000004", "8-K", "1.03", "2026-12-17T01:00:00Z")));
		sec.files.put("p.htm", "<html><body><p>Item 2.01 Completion</p></body></html>");

		service.collect();

		assertThat(items.rows).extracting(row -> row.item().updateType())
			.containsExactly(UpdateType.SEC_ACQUISITION, UpdateType.SEC_BANKRUPTCY);
	}

	@Test
	@DisplayName("2.02는 파일 이름이 아니라 문서 유형이 EX-99.1인 파일의 앞 5,000자를 발췌한다")
	void excerptsEx991ForEarnings() {
		sec.filings.put(CIK, List.of(filing("0001000001-26-000010", "8-K", "2.02,9.01", "2026-12-17T21:20:51Z")));
		sec.files.put("0001000001-26-000010-index-headers.html",
			"<TYPE>8-K\n<FILENAME>p.htm\n<TYPE>EX-99.1\n<FILENAME>q3release-fake.htm\n");
		sec.files.put("q3release-fake.htm", "<html><body><p>Revenue was $1.0 billion</p><p>"
			+ "x".repeat(6000) + "</p></body></html>");

		service.collect();

		FakeUpdateItemMapper.Row row = items.find(UpdateSource.SEC, "0001000001-26-000010");
		assertThat(row.item().updateType()).isEqualTo(UpdateType.SEC_EARNINGS);
		assertThat(items.texts.get(row.id())).startsWith("Revenue was $1.0 billion").hasSize(5000);
		assertThat(row.item().sourceUrl()).isEqualTo(
			"https://www.sec.gov/Archives/edgar/data/1000001/000100000126000010/0001000001-26-000010-index.htm");
	}

	@Test
	@DisplayName("2.02에 EX-99.1이 없으면 8-K 본문으로 대신하지 않고 발췌 없이 저장한다")
	void earningsWithoutEx991HasNoExcerpt() {
		sec.filings.put(CIK, List.of(filing("0001000001-26-000011", "8-K", "2.02,9.01", "2026-12-17T21:20:51Z")));
		sec.files.put("0001000001-26-000011-index-headers.html", "<TYPE>8-K\n<FILENAME>p.htm\n");
		sec.files.put("p.htm", "<html><body><p>See Exhibit 99.1</p></body></html>");

		assertThat(service.collect().status()).isEqualTo(BatchStatus.SUCCESS);

		FakeUpdateItemMapper.Row row = items.find(UpdateSource.SEC, "0001000001-26-000011");
		assertThat(row.item().status()).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(items.texts).doesNotContainKey(row.id());
		assertThat(sec.calls).doesNotContain("archive:p.htm");
	}

	@Test
	@DisplayName("published_at은 UTC 접수 시각이고 published_date는 한국 날짜다. 한국 날짜가 하루 넘어가면 다음 날이다")
	void publishedAtIsUtcAndDateIsKorean() {
		sec.filings.put(CIK, List.of(filing("0001000001-26-000011", "8-K", "1.03", "2026-12-16T16:30:00Z"),
			filing("0001000001-26-000012", "8-K", "1.03", "2026-12-16T14:59:59Z")));
		sec.files.put("p.htm", "<p>Item 1.03</p>");

		service.collect();

		assertThat(items.find(UpdateSource.SEC, "0001000001-26-000011").item()).satisfies(item -> {
			assertThat(item.publishedAt()).isEqualTo(LocalDateTime.of(2026, 12, 16, 16, 30));
			assertThat(item.publishedDate()).isEqualTo(LocalDate.of(2026, 12, 17));
		});
		assertThat(items.find(UpdateSource.SEC, "0001000001-26-000012").item().publishedDate())
			.isEqualTo(LocalDate.of(2026, 12, 16));
	}

	@Test
	@DisplayName("8-K/A는 원 공시와 잇지 않고 정정 표시만 단다")
	void amendmentIsMarkedOnly() {
		sec.filings.put(CIK, List.of(filing("0001000001-26-000013", "8-K/A", "2.01", "2026-12-17T01:00:00Z")));
		sec.files.put("p.htm", "<p>Amendment</p>");

		service.collect();

		assertThat(items.find(UpdateSource.SEC, "0001000001-26-000013").item()).satisfies(item -> {
			assertThat(item.isCorrection()).isTrue();
			assertThat(item.correctsItemId()).isNull();
		});
	}

	@Test
	@DisplayName("받을 구간 밖의 공시는 받지 않고, 새로 대상이 된 기업은 최근 7일을 거슬러 받는다. 7일이 지난 공시는 SKIPPED다")
	void backfillsNewTargetAndSkipsStale() {
		companies.put(CompanyMarket.US, "BBB", null, "1000002", false, false);
		holdings.add(new UpdateHoldingRow("E1", "BBB", "해외(뉴욕)", new BigDecimal("6.0")));
		sec.filings.put(CIK, List.of(filing("0001000001-26-000020", "8-K", "1.03", "2026-12-12T01:00:00Z")));
		sec.filings.put("1000002", List.of(filing("0001000002-26-000021", "8-K", "1.03", "2026-12-13T01:00:00Z")));
		sec.files.put("p.htm", "<p>Item 1.03</p>");

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		assertThat(items.find(UpdateSource.SEC, "0001000001-26-000020")).isNull();
		assertThat(items.find(UpdateSource.SEC, "0001000002-26-000021").item().status())
			.isEqualTo(UpdateStatus.COLLECTED);
		assertThat(companies.find(CompanyMarket.US, "BBB").orElseThrow().needsBackfill()).isFalse();
		assertThat(states.find(UpdateSource.SEC).lastSuccessDate()).isEqualTo(TODAY);
	}

	@Test
	@DisplayName("첫 수집은 미국 기업의 거슬러 받기 플래그만 끄고, 7일 전부터 받은 지난 공시는 원문 없이 SKIPPED다")
	void firstRunClearsUsBackfill() {
		states.rows.clear();
		companies.put(CompanyMarket.KR, "100000", "00000001", null, true, true);
		companies.put(CompanyMarket.US, "BBB", null, "1000002", true, true);
		holdings.add(new UpdateHoldingRow("E1", "BBB", "해외(뉴욕)", new BigDecimal("6.0")));
		sec.filings.put(CIK, List.of(filing("0001000001-26-000030", "8-K", "1.03", "2026-12-11T01:00:00Z")));

		service.collect();

		assertThat(items.find(UpdateSource.SEC, "0001000001-26-000030").item().status())
			.isEqualTo(UpdateStatus.SKIPPED);
		assertThat(sec.calls).noneMatch(call -> call.startsWith("archive"));
		assertThat(companies.find(CompanyMarket.US, "BBB").orElseThrow().needsBackfill()).isFalse();
		assertThat(companies.find(CompanyMarket.KR, "100000").orElseThrow().needsBackfill()).isTrue();
	}

	@Test
	@DisplayName("호출이 실패하면 실패 결과를 돌려주고 출처 상태와 거슬러 받기 플래그를 그대로 둔다")
	void failureKeepsState() {
		companies.put(CompanyMarket.US, "BBB", null, "1000002", false, false);
		holdings.add(new UpdateHoldingRow("E1", "BBB", "해외(뉴욕)", new BigDecimal("6.0")));
		sec.failure = BatchErrorType.AUTH_REQUEST;

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST);
		assertThat(states.find(UpdateSource.SEC).lastSuccessDate()).isEqualTo(TODAY.minusDays(3));
		assertThat(companies.find(CompanyMarket.US, "BBB").orElseThrow().needsBackfill()).isTrue();
	}

	@Test
	@DisplayName("첫 수집이 실패하면 미국 기업의 거슬러 받기 플래그를 끄지 않는다")
	void failedFirstRunKeepsUsBackfill() {
		states.rows.clear();
		companies.put(CompanyMarket.US, "BBB", null, "1000002", true, true);
		holdings.add(new UpdateHoldingRow("E1", "BBB", "해외(뉴욕)", new BigDecimal("6.0")));
		sec.failure = BatchErrorType.TRANSIENT_CALL;

		assertThat(service.collect().status()).isEqualTo(BatchStatus.FAILED);

		assertThat(companies.find(CompanyMarket.US, "BBB").orElseThrow().needsBackfill()).isTrue();
		assertThat(states.find(UpdateSource.SEC)).isNull();
	}

	@Test
	@DisplayName("받은 공시 목록을 읽지 못하면 그 기업을 건너뛰지 않고 실패로 두어 출처 상태를 넘기지 않는다")
	void unreadableSubmissionsFailsRun() {
		sec.malformedCiks.add(CIK);

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.errorType()).isEqualTo(BatchErrorType.VALIDATION);
		assertThat(states.find(UpdateSource.SEC).lastSuccessDate()).isEqualTo(TODAY.minusDays(3));
	}

	@Test
	@DisplayName("다시 받아도 같은 공시는 한 행이다")
	void collectingTwiceKeepsOneRow() {
		sec.filings.put(CIK, List.of(filing("0001000001-26-000040", "8-K", "1.03", "2026-12-17T01:00:00Z")));
		sec.files.put("p.htm", "<p>Item 1.03</p>");

		service.collect();
		service.collect();

		assertThat(items.rows).hasSize(1);
	}

	@Test
	@DisplayName("공시 파일이 없으면(404) 그 공시만 발췌 없이 저장하고, SEC에 없는 CIK는 건너뛰며 수집은 성공한다")
	void missingFileDoesNotStopCollection() {
		companies.put(CompanyMarket.US, "BBB", null, "1000002", true, false);
		companies.put(CompanyMarket.US, "CCC", null, "1000003", true, false);
		holdings.add(new UpdateHoldingRow("E1", "BBB", "해외(뉴욕)", new BigDecimal("6.0")));
		holdings.add(new UpdateHoldingRow("E1", "CCC", "해외(뉴욕)", new BigDecimal("6.0")));
		sec.missingCiks.add("1000002");
		sec.filings.put(CIK, List.of(filing("0001000001-26-000050", "8-K", "2.02", "2026-12-17T01:00:00Z")));
		sec.filings.put("1000003", List.of(filing("0001000003-26-000051", "8-K", "1.03", "2026-12-17T01:00:00Z")));
		sec.files.put("p.htm", "<p>Item 1.03</p>");

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		FakeUpdateItemMapper.Row earnings = items.find(UpdateSource.SEC, "0001000001-26-000050");
		assertThat(earnings.item().status()).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(items.texts).doesNotContainKey(earnings.id());
		assertThat(items.find(UpdateSource.SEC, "0001000003-26-000051")).isNotNull();
		assertThat(states.find(UpdateSource.SEC).lastSuccessDate()).isEqualTo(TODAY);
	}

	@Test
	@DisplayName("같은 CIK의 두 티커가 모두 대상이어도 공시 목록은 한 번 받고, 소식은 먼저 만든 연결 행에 단다")
	void fetchesEachCikOnce() {
		companies.put(CompanyMarket.US, "AAAB", null, CIK, true, true);
		holdings.add(new UpdateHoldingRow("E1", "AAAB", "해외(나스닥)", new BigDecimal("2.0")));
		sec.filings.put(CIK, List.of(filing("0001000001-26-000060", "8-K", "1.03", "2026-12-13T01:00:00Z")));
		sec.files.put("p.htm", "<p>Item 1.03</p>");

		service.collect();

		assertThat(sec.calls).filteredOn(call -> call.startsWith("submissions")).containsExactly(
			"submissions:" + CIK);
		long firstId = companies.find(CompanyMarket.US, "AAA").orElseThrow().id();
		assertThat(items.find(UpdateSource.SEC, "0001000001-26-000060").item().companyId()).isEqualTo(firstId);
		assertThat(companies.find(CompanyMarket.US, "AAAB").orElseThrow().needsBackfill()).isFalse();
	}

	private static SecFiling filing(String accession, String form, String items, String acceptedAt) {
		return new SecFiling(accession, form, items.isEmpty() ? List.of() : List.of(items.split(",")),
			Instant.parse(acceptedAt), "p.htm");
	}
}
