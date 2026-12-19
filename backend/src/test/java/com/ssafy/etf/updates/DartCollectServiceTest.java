package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
 * DART 공시 수집 흐름 (data-pipeline.md 'ETF 소식 수집', Issue #346). 기업·공시·원문은 모두 가짜다.
 * 오늘은 한국 날짜 2026-12-18이다.
 */
class DartCollectServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);
	private static final String CORP_A = "00000001";
	private static final String CORP_B = "00000002";
	private static final String CORP_C = "00000003";
	private static final String RIGHTS = "주요사항보고서(유상증자결정)";

	private final FakeUpdateCompanyMapper companies = new FakeUpdateCompanyMapper();
	private final FakeUpdateItemMapper items = new FakeUpdateItemMapper();
	private final FakeUpdateSourceStateMapper states = new FakeUpdateSourceStateMapper();
	private final FakeDartClient dart = new FakeDartClient();
	private final List<UpdateHoldingRow> holdings = new ArrayList<>();
	private final MutableClock clock = new MutableClock(Instant.parse("2026-12-18T03:00:00Z"));
	private DartCollectService service;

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
		UpdateCompanyDirectoryService directory = new UpdateCompanyDirectoryService(market -> List.of(), companies,
			clock);
		UpdateTargetService targetService = new UpdateTargetService(holdingMapper, companies, directory);
		UpdateCaller caller = new UpdateCaller("DART", Duration.ZERO, Duration.ZERO, Duration::isZero);
		service = new DartCollectService(dart, caller, targetService, companies, items,
			new UpdateItemWriter(items, clock), states, new UpdateCollectCompletion(companies, states), clock);
		companies.put(CompanyMarket.KR, "100000", CORP_A, null, true, false);
		holdings.add(holding("100000", "6.0"));
	}

	@Test
	@DisplayName("첫 수집(출처 상태 없음)은 거슬러 받지 않고 국내 기업의 플래그만 끄며 미국 기업의 플래그는 그대로다")
	void firstRunClearsOnlyKoreanBackfill() {
		companies.put(CompanyMarket.KR, "200000", CORP_B, null, false, false);
		companies.put(CompanyMarket.US, "AAA", null, "1", true, true);
		holdings.add(holding("200000", "7.0"));

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		assertThat(dart.listCalls).allSatisfy(query -> {
			assertThat(query.corpCode()).isNull();
			assertThat(query.from()).isEqualTo(TODAY.minusDays(7));
			assertThat(query.to()).isEqualTo(TODAY);
		});
		assertThat(companies.find(CompanyMarket.KR, "200000").orElseThrow().needsBackfill()).isFalse();
		assertThat(companies.find(CompanyMarket.US, "AAA").orElseThrow().needsBackfill()).isTrue();
		assertThat(states.find(UpdateSource.DART).lastSuccessDate()).isEqualTo(TODAY);
	}

	@Test
	@DisplayName("수집 사이에 5%를 넘은 기업은 다음 수집에서 대상이 되고, 이미 지난 날짜의 공시(최근 7일)도 거슬러 받아 저장한다")
	void newTargetIsBackfilled() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		companies.put(CompanyMarket.KR, "200000", CORP_B, null, false, false);
		holdings.add(holding("200000", "7.0"));
		dart.add(CORP_B, RIGHTS, "20261215000001", TODAY.minusDays(3), "B");
		dart.documents.put("20261215000001", decisionXml(""));

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		assertThat(dart.listCalls).filteredOn(query -> CORP_B.equals(query.corpCode())).allSatisfy(query -> {
			assertThat(query.from()).isEqualTo(TODAY.minusDays(6));
			assertThat(query.to()).isEqualTo(TODAY);
		}).isNotEmpty();
		assertThat(items.find(UpdateSource.DART, "20261215000001")).isNotNull();
		assertThat(companies.find(CompanyMarket.KR, "200000")).hasValueSatisfying(company -> {
			assertThat(company.isTarget()).isTrue();
			assertThat(company.needsBackfill()).isFalse();
		});
	}

	@Test
	@DisplayName("거슬러 받기가 실패하면 플래그가 켜진 채 남고 다음 실행이 다시 받는다")
	void failedBackfillIsRetriedNextRun() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		companies.put(CompanyMarket.KR, "200000", CORP_B, null, false, false);
		holdings.add(holding("200000", "7.0"));
		dart.add(CORP_B, RIGHTS, "20261215000001", TODAY.minusDays(3), "B");
		dart.documents.put("20261215000001", decisionXml(""));
		dart.failures.put("list-corp", BatchErrorType.TRANSIENT_CALL);

		BatchResult failed = service.collect();

		assertThat(failed.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(failed.errorType()).isEqualTo(BatchErrorType.TRANSIENT_CALL);
		assertThat(companies.find(CompanyMarket.KR, "200000").orElseThrow().needsBackfill()).isTrue();

		dart.failures.clear();
		assertThat(service.collect().status()).isEqualTo(BatchStatus.SUCCESS);

		assertThat(items.find(UpdateSource.DART, "20261215000001")).isNotNull();
		assertThat(companies.find(CompanyMarket.KR, "200000").orElseThrow().needsBackfill()).isFalse();
	}

	@Test
	@DisplayName("같은 날짜를 두 번 받아도, 거슬러 받기와 날짜별 수집이 같은 공시를 받아도 소식은 한 행이다")
	void collectingTwiceKeepsOneRow() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		companies.put(CompanyMarket.KR, "200000", CORP_B, null, false, false);
		holdings.add(holding("200000", "7.0"));
		dart.add(CORP_B, RIGHTS, "20261218000001", TODAY, "B");
		dart.add(CORP_A, "영업(잠정)실적(공정공시)", "20261218000002", TODAY, "I");
		dart.documents.put("20261218000001", decisionXml(""));
		dart.documents.put("20261218000002", html("매출액 | 100"));

		service.collect();
		service.collect();

		assertThat(items.rows).hasSize(2);
		assertThat(items.texts).hasSize(2);
	}

	@Test
	@DisplayName("받는 유형 밖의 공시, 자회사 주요경영사항 공시, 합병등종료보고서, 대상이 아닌 기업의 공시는 저장하지 않는다")
	void ignoresNonReceivedDisclosures() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		dart.add(CORP_A, "주요사항보고서(자기주식취득결정)", "20261218000001", TODAY, "B");
		dart.add(CORP_A, "연결재무제표기준영업(잠정)실적(공정공시)(자회사의 주요경영사항)", "20261218000002", TODAY, "I");
		dart.add(CORP_A, "합병등종료보고서(합병)", "20261218000003", TODAY, "B");
		dart.add("00000099", RIGHTS, "20261218000004", TODAY, "B");

		service.collect();

		assertThat(items.rows).isEmpty();
		assertThat(dart.documentCalls).isEmpty();
	}

	@Test
	@DisplayName("기재정정 공시는 최초제출일과 같은 접수일의 원 공시를 가리킨다")
	void linksCorrectionToOriginal() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY.minusDays(3));
		dart.add(CORP_A, RIGHTS, "20261215000001", TODAY.minusDays(3), "B");
		dart.add(CORP_A, "[기재정정]" + RIGHTS, "20261218000001", TODAY, "B");
		dart.documents.put("20261215000001", decisionXml(""));
		dart.documents.put("20261218000001", decisionXml("2026-12-15"));

		service.collect();

		FakeUpdateItemMapper.Row original = items.find(UpdateSource.DART, "20261215000001");
		assertThat(items.find(UpdateSource.DART, "20261218000001").item()).satisfies(item -> {
			assertThat(item.isCorrection()).isTrue();
			assertThat(item.correctsItemId()).isEqualTo(original.id());
		});
	}

	@Test
	@DisplayName("같은 날 같은 이름의 원 공시 후보가 2건이면 잇지 않고 정정 표시만 단다")
	void doesNotLinkAmbiguousCorrection() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY.minusDays(3));
		dart.add(CORP_A, RIGHTS, "20261215000001", TODAY.minusDays(3), "B");
		dart.add(CORP_A, RIGHTS, "20261215000002", TODAY.minusDays(3), "B");
		dart.add(CORP_A, "[기재정정]" + RIGHTS, "20261218000001", TODAY, "B");
		dart.documents.put("20261215000001", decisionXml(""));
		dart.documents.put("20261215000002", decisionXml(""));
		dart.documents.put("20261218000001", decisionXml("2026-12-15"));

		service.collect();

		assertThat(items.find(UpdateSource.DART, "20261218000001").item()).satisfies(item -> {
			assertThat(item.isCorrection()).isTrue();
			assertThat(item.correctsItemId()).isNull();
		});
	}

	@Test
	@DisplayName("원문 파일이 없는 첨부정정 공시(014)는 원문 없이 정정 표시만 단 소식으로 저장한다")
	void savesCorrectionWithoutDocument() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		dart.add(CORP_A, "[첨부정정]주요사항보고서(회사합병결정)", "20261218000001", TODAY, "B");

		assertThat(service.collect().status()).isEqualTo(BatchStatus.SUCCESS);

		FakeUpdateItemMapper.Row row = items.find(UpdateSource.DART, "20261218000001");
		assertThat(row.item().isCorrection()).isTrue();
		assertThat(row.item().status()).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(items.texts).doesNotContainKey(row.id());
	}

	@Test
	@DisplayName("수집 때 발표일이 7일을 넘은 공시는 원문 없이 SKIPPED로, 최근 7일 공시는 발췌와 함께 COLLECTED로 저장한다")
	void staleDisclosureIsSkipped() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 8, 9, 0), TODAY.minusDays(10));
		dart.add(CORP_A, RIGHTS, "20261211000001", TODAY.minusDays(7), "B");
		dart.add(CORP_A, RIGHTS, "20261212000001", TODAY.minusDays(6), "B");
		dart.documents.put("20261211000001", decisionXml(""));
		dart.documents.put("20261212000001", decisionXml(""));

		service.collect();

		FakeUpdateItemMapper.Row stale = items.find(UpdateSource.DART, "20261211000001");
		FakeUpdateItemMapper.Row recent = items.find(UpdateSource.DART, "20261212000001");
		assertThat(stale.item().status()).isEqualTo(UpdateStatus.SKIPPED);
		assertThat(items.texts).doesNotContainKey(stale.id());
		assertThat(recent.item().status()).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(items.texts.get(recent.id())).startsWith("1. 신주의 종류와 수");
		assertThat(dart.documentCalls).containsExactly("20261212000001");
		assertThat(recent.item().sourceUrl()).isEqualTo(
			"https://dart.fss.or.kr/dsaf001/main.do?rcpNo=20261212000001");
		assertThat(recent.item().publishedAt()).isNull();
	}

	@Test
	@DisplayName("한 번에 최대 14일까지만 받고, 성공하면 받은 마지막 날짜를 남긴다")
	void capsWindowAt14Days() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 11, 20, 9, 0), TODAY.minusDays(20));

		service.collect();

		assertThat(dart.listCalls).allSatisfy(query -> {
			assertThat(query.from()).isEqualTo(TODAY.minusDays(20));
			assertThat(query.to()).isEqualTo(TODAY.minusDays(7));
		});
		assertThat(states.find(UpdateSource.DART).lastSuccessDate()).isEqualTo(TODAY.minusDays(7));
	}

	@Test
	@DisplayName("외부 API가 실패하면 실패 결과를 돌려주고 출처 상태는 앞 실행의 성공 그대로 두며, 다음 실행이 그 날짜부터 받는다")
	void failureKeepsSourceState() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 16, 9, 0), TODAY.minusDays(2));
		assertThat(service.collect().status()).isEqualTo(BatchStatus.SUCCESS);
		UpdateSourceState morning = states.find(UpdateSource.DART);
		assertThat(morning.lastSuccessDate()).isEqualTo(TODAY);

		clock.advance(Duration.ofHours(6));
		dart.failures.put("list", BatchErrorType.AUTH_REQUEST);
		BatchResult failed = service.collect();

		assertThat(failed.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(failed.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST);
		assertThat(states.find(UpdateSource.DART)).isEqualTo(morning);

		dart.failures.clear();
		dart.listCalls.clear();
		service.collect();
		assertThat(dart.listCalls).allSatisfy(query -> assertThat(query.from()).isEqualTo(TODAY));
	}

	@Test
	@DisplayName("원문 하나가 읽히지 않으면(빈 Zip) 그 공시만 발췌 없이 저장하고 다음 공시와 출처 상태 갱신은 이어 간다")
	void unreadableDocumentDoesNotStopCollection() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		dart.add(CORP_A, RIGHTS, "20261218000001", TODAY, "B");
		dart.add(CORP_A, "영업(잠정)실적(공정공시)", "20261218000002", TODAY, "I");
		dart.documents.put("20261218000001", emptyZip());
		dart.documents.put("20261218000002", html("매출액 | 100"));

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		FakeUpdateItemMapper.Row broken = items.find(UpdateSource.DART, "20261218000001");
		assertThat(broken.item().status()).isEqualTo(UpdateStatus.COLLECTED);
		assertThat(items.texts).doesNotContainKey(broken.id());
		assertThat(items.texts.get(items.find(UpdateSource.DART, "20261218000002").id())).contains("매출액");
		assertThat(states.find(UpdateSource.DART).lastSuccessAt()).isEqualTo(LocalDateTime.of(2026, 12, 18, 3, 0));
	}

	@Test
	@DisplayName("거슬러 받기가 한 기업에서 실패하면 앞서 마친 기업의 플래그도 켜 둔다. 수집 전체가 성공해야 끈다")
	void backfillFlagsStayUntilWholeRunSucceeds() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		companies.put(CompanyMarket.KR, "200000", CORP_B, null, false, false);
		companies.put(CompanyMarket.KR, "300000", CORP_C, null, false, false);
		holdings.add(holding("200000", "7.0"));
		holdings.add(holding("300000", "8.0"));
		dart.failures.put("list-corp:" + CORP_C, BatchErrorType.TRANSIENT_CALL);

		assertThat(service.collect().status()).isEqualTo(BatchStatus.FAILED);

		assertThat(dart.listCalls).anyMatch(query -> CORP_B.equals(query.corpCode()));
		assertThat(companies.find(CompanyMarket.KR, "200000").orElseThrow().needsBackfill()).isTrue();
		assertThat(companies.find(CompanyMarket.KR, "300000").orElseThrow().needsBackfill()).isTrue();
	}

	@Test
	@DisplayName("같은 응답에서 정정 공시가 두 원 공시 사이에 접수돼도 원 공시를 모두 본 뒤 판정해 후보 2건이면 잇지 않는다")
	void judgesCorrectionAfterAllOriginals() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		dart.add(CORP_A, RIGHTS, "20261218000001", TODAY, "B");
		dart.add(CORP_A, "[기재정정]" + RIGHTS, "20261218000002", TODAY, "B");
		dart.add(CORP_A, RIGHTS, "20261218000003", TODAY, "B");
		dart.documents.put("20261218000001", decisionXml(""));
		dart.documents.put("20261218000002", decisionXml("2026-12-18"));
		dart.documents.put("20261218000003", decisionXml(""));

		service.collect();

		assertThat(items.find(UpdateSource.DART, "20261218000002").item().correctsItemId()).isNull();
	}

	@Test
	@DisplayName("상태 코드도 없는 원문 응답(HTML)은 그 공시만 발췌 없이 저장하고 수집은 성공한다")
	void statuslessDocumentIsSavedWithoutExcerpt() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		dart.add(CORP_A, RIGHTS, "20261218000001", TODAY, "B");
		dart.documents.put("20261218000001", "<html>점검 중</html>".getBytes(StandardCharsets.UTF_8));

		assertThat(service.collect().status()).isEqualTo(BatchStatus.SUCCESS);

		assertThat(items.texts).doesNotContainKey(items.find(UpdateSource.DART, "20261218000001").id());
	}

	@Test
	@DisplayName("DB 오류 같은 예외도 그때까지 센 건수와 예외 종류만 담은 실패 결과로 바꾸고 출처 상태는 그대로 둔다")
	void unexpectedExceptionBecomesFailedResult() {
		states.upsert(UpdateSource.DART, LocalDateTime.of(2026, 12, 17, 9, 0), TODAY);
		UpdateSourceState before = states.find(UpdateSource.DART);
		dart.add(CORP_A, RIGHTS, "20261218000001", TODAY, "B");
		dart.add(CORP_A, RIGHTS, "20261218000002", TODAY, "B");
		dart.documents.put("20261218000001", decisionXml(""));
		dart.documents.put("20261218000002", decisionXml(""));
		items.failOnInsert = "20261218000002";

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.totalCount()).isEqualTo(2);
		assertThat(result.successCount()).isEqualTo(1);
		assertThat(result.errorType()).isNull();
		assertThat(result.errorMessage()).isEqualTo("작업 예외로 중단: IllegalStateException");
		assertThat(states.find(UpdateSource.DART)).isEqualTo(before);
	}

	/** 'PK'로 시작해 Zip으로 보이지만 항목이 없는 원문 */
	private static byte[] emptyZip() {
		return "PK".getBytes(StandardCharsets.US_ASCII);
	}

	private static UpdateHoldingRow holding(String code, String weight) {
		return new UpdateHoldingRow("E1", code, "코스피", new BigDecimal(weight));
	}

	private static byte[] decisionXml(String originalFilingDate) {
		String correction = originalFilingDate.isEmpty() ? ""
			: "<TABLE><TR><TD>정정대상 공시서류의 최초제출일</TD><TD>" + originalFilingDate + "</TD></TR></TABLE>";
		return DartDocumentExtractorTest.zip("<DOCUMENT><BODY>" + correction
			+ "<TABLE><TR><TD>1. 신주의 종류와 수</TD><TE>100</TE></TR></TABLE><P>【 뒤 】</P></BODY></DOCUMENT>",
			StandardCharsets.UTF_8);
	}

	private static byte[] html(String body) {
		return DartDocumentExtractorTest.zip("<html><body><p>" + body + "</p></body></html>", StandardCharsets.UTF_8);
	}
}
