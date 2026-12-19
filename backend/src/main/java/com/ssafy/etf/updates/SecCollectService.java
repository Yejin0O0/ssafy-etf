package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchStatus;

/**
 * SEC 공시 수집({@code SEC_COLLECT}, data-pipeline.md 'ETF 소식 수집').
 * <ol>
 *   <li>대상을 다시 판정한다. 연결 행이 없는 후보가 있으면 티커–CIK 목록을 한 번 다시 받는다.</li>
 *   <li>대상 CIK마다 submissions JSON에서 8-K·8-K/A이고 항목에 2.02·2.01·1.03이 있는 공시만 남긴다.
 *   발표일(접수 시각의 한국 날짜)이 받을 구간 안이거나, 거슬러 받을 기업이면 최근 7일 안인 공시다.</li>
 *   <li>2.02는 공시 색인({@code -index-headers.html})에서 문서 유형이 EX-99.1인 파일의 앞 5,000자를, 2.01·1.03은 8-K 본문의 앞
 *   5,000자를 발췌한다. EX-99.1이 없으면 다른 문서로 대신하지 않고 발췌 없이 저장한다(updates-content.md 해설 입력).</li>
 *   <li>8-K/A는 원 공시와 잇지 않고 정정 표시만 단다.</li>
 *   <li>모두 성공하면 거슬러 받기 플래그를 끄고 출처 상태를 갱신한다. 첫 수집은 거슬러 받지 않고 미국 기업의 플래그만 끈다.</li>
 * </ol>
 */
@Service
public class SecCollectService {

	private static final Logger log = LoggerFactory.getLogger(SecCollectService.class);

	static final Set<String> FORMS = Set.of("8-K", "8-K/A");
	static final String AMENDMENT = "8-K/A";
	static final String EARNINGS_EXHIBIT = "EX-99.1";
	private static final String ARCHIVE_URL = "https://www.sec.gov/Archives/edgar/data/";

	private final SecClient client;
	private final UpdateCaller caller;
	private final UpdateTargetService targetService;
	private final UpdateCompanyMapper companyMapper;
	private final UpdateItemMapper itemMapper;
	private final UpdateItemWriter writer;
	private final UpdateSourceStateMapper stateMapper;
	private final UpdateCollectCompletion completion;
	private final Clock clock;

	public SecCollectService(SecClient client,
		@Qualifier(UpdateConfig.SEC_CALLER)
		UpdateCaller caller, UpdateTargetService targetService, UpdateCompanyMapper companyMapper,
		UpdateItemMapper itemMapper, UpdateItemWriter writer, UpdateSourceStateMapper stateMapper,
		UpdateCollectCompletion completion, Clock clock) {
		this.client = client;
		this.caller = caller;
		this.targetService = targetService;
		this.companyMapper = companyMapper;
		this.itemMapper = itemMapper;
		this.writer = writer;
		this.stateMapper = stateMapper;
		this.completion = completion;
		this.clock = clock;
	}

	public BatchResult collect() {
		int matched = 0;
		int saved = 0;
		try {
			targetService.judge(CompanyMarket.US, true);
			UpdateSourceState state = stateMapper.find(UpdateSource.SEC);
			UpdateWindow window = UpdateWindow.of(clock, state);
			Set<Long> backfill = companyMapper.findBackfillTargets(CompanyMarket.US).stream().map(UpdateCompany::id)
				.collect(Collectors.toCollection(HashSet::new));
			// 주식 종류만 다른 티커(같은 CIK)는 한 기업이다. 공시는 CIK마다 한 번 받고, 먼저 만든 연결 행에 단다
			Map<String, List<UpdateCompany>> byCik = companyMapper.findTargets(CompanyMarket.US).stream()
				.filter(company -> company.cik() != null)
				.collect(Collectors.groupingBy(UpdateCompany::cik, LinkedHashMap::new, Collectors.toList()));
			for (List<UpdateCompany> rows : byCik.values()) {
				UpdateCompany company = rows.getFirst();
				Optional<List<SecFiling>> fetched = submissions(company.cik());
				if (fetched.isEmpty()) {
					continue;
				}
				boolean backfilling = rows.stream().anyMatch(row -> backfill.contains(row.id()));
				for (SecFiling filing : fetched.get()) {
					Optional<UpdateType> type = type(filing);
					LocalDate published = publishedDate(filing);
					if (type.isEmpty() || !inRange(published, window, backfilling)) {
						continue;
					}
					matched++;
					if (!itemMapper.exists(UpdateSource.SEC, filing.accessionNumber())
						&& save(company, filing, type.get(), published, window)) {
						saved++;
					}
				}
			}
			// 플래그는 수집 전체가 성공한 뒤 출처 상태와 함께 끈다
			completion.complete(UpdateSource.SEC, CompanyMarket.US, state == null, backfill, now(), window.to());
			log.info("SEC 공시 수집 성공: from={}, to={}, matched={}, saved={}", window.from(), window.to(), matched,
				saved);
			return BatchResult.success(matched, saved, 0);
		} catch (UpdateCallException e) {
			log.warn("SEC 공시 수집 실패: type={}, reason={}", e.errorType(), e.getMessage());
			return new BatchResult(BatchStatus.FAILED, matched, saved, null, e.errorType(), e.getMessage());
		} catch (RuntimeException e) {
			// 사유에는 예외 종류만 남긴다(메시지에 DB 원본 값이 있을 수 있다, Issue #240)
			log.error("SEC 공시 수집 예외로 중단", e);
			return new BatchResult(BatchStatus.FAILED, matched, saved, null, null,
				DartCollectService.UNEXPECTED_FAILURE + e.getClass().getSimpleName());
		}
	}

	/**
	 * 그 CIK의 공시 목록. SEC에 그 CIK가 없으면(404·410, ④) 그 기업만 건너뛴다. 받은 목록을 읽지 못한 것은 건너뛰지 않고 작업을 실패로
	 * 둔다. 건너뛰고 상태를 넘기면 그 사이 공시를 다시 받지 않기 때문이다.
	 */
	private Optional<List<SecFiling>> submissions(String cik) {
		String body;
		try {
			body = caller.call("submissions", () -> client.submissions(cik));
		} catch (UpdateCallException e) {
			if (e.errorType() != BatchErrorType.VALIDATION) {
				throw e;
			}
			log.warn("SEC에 없는 CIK라 이 기업을 건너뛴다: cik={}, reason={}", cik, e.getMessage());
			return Optional.empty();
		}
		return Optional.of(SecResponses.parseSubmissions(body));
	}

	/** 받는 8-K 항목. 한 공시에 여럿이면 파산 → 인수·처분 → 실적 순으로 고른다 */
	static Optional<UpdateType> type(SecFiling filing) {
		if (!FORMS.contains(filing.form())) {
			return Optional.empty();
		}
		if (filing.items().contains("1.03")) {
			return Optional.of(UpdateType.SEC_BANKRUPTCY);
		}
		if (filing.items().contains("2.01")) {
			return Optional.of(UpdateType.SEC_ACQUISITION);
		}
		if (filing.items().contains("2.02")) {
			return Optional.of(UpdateType.SEC_EARNINGS);
		}
		return Optional.empty();
	}

	/** 접수 시각(UTC)을 한국 시각으로 바꾼 날짜(UPD-07 보충 '발표일') */
	static LocalDate publishedDate(SecFiling filing) {
		return filing.acceptedAt().atZone(UpdateWindow.KOREA).toLocalDate();
	}

	private static boolean inRange(LocalDate published, UpdateWindow window, boolean backfilling) {
		boolean inWindow = !published.isBefore(window.from()) && !published.isAfter(window.to());
		boolean recent = backfilling && !published.isBefore(window.recentStart()) && !published.isAfter(
			window.today());
		return inWindow || recent;
	}

	private boolean save(UpdateCompany company, SecFiling filing, UpdateType type, LocalDate published,
		UpdateWindow window) {
		boolean stale = window.isStale(published);
		String excerpt = stale ? null : excerpt(company.cik(), filing, type);
		NewUpdateItem item = new NewUpdateItem(UpdateSource.SEC, filing.accessionNumber(), type, title(filing),
			published, LocalDateTime.ofInstant(filing.acceptedAt(), ZoneOffset.UTC), indexUrl(company.cik(), filing),
			company.id(), null, AMENDMENT.equals(filing.form()), stale ? UpdateStatus.SKIPPED : UpdateStatus.COLLECTED);
		return writer.save(item, excerpt);
	}

	/**
	 * 발췌. 파일 하나가 없거나 읽히지 않는 것(④)은 그 공시만 발췌 없이 저장하고 수집은 이어 간다. 상태를 넘기지 못하면 다음 실행이 같은 공시에서
	 * 또 멈추기 때문이다. 키·호출 오류(①③)는 작업을 멈춘다.
	 */
	private String excerpt(String cik, SecFiling filing, UpdateType type) {
		try {
			return readExcerpt(cik, filing, type);
		} catch (UpdateCallException e) {
			if (e.errorType() != BatchErrorType.VALIDATION) {
				throw e;
			}
			log.warn("SEC 원문을 읽지 못해 발췌 없이 저장한다: accessionNumber={}, reason={}", filing.accessionNumber(),
				e.getMessage());
			return null;
		}
	}

	private String readExcerpt(String cik, SecFiling filing, UpdateType type) {
		String fileName = filing.primaryDocument();
		if (type == UpdateType.SEC_EARNINGS) {
			String headers = caller.call("index-headers",
				() -> client.archive(cik, filing.accessionNumber(), filing.accessionNumber() + "-index-headers.html"));
			// 실적 해설의 근거는 EX-99.1뿐이다. 8-K 본문은 '첨부 참조'뿐이라 대신 쓰지 않는다
			fileName = SecResponses.fileOfType(headers, EARNINGS_EXHIBIT).orElse(null);
		}
		if (fileName == null || fileName.isBlank()) {
			return null;
		}
		String file = fileName;
		String document = caller.call("document", () -> client.archive(cik, filing.accessionNumber(), file));
		return SourceTextFormatter.truncate(SourceTextFormatter.toText(document));
	}

	static String title(SecFiling filing) {
		return filing.form() + " " + String.join(", ", filing.items());
	}

	/** 8-K 공시 색인 페이지(UPD-05 보충 '원문 근거와 출처') */
	static String indexUrl(String cik, SecFiling filing) {
		return ARCHIVE_URL + cik + "/" + filing.accessionNumber().replace("-", "") + "/" + filing.accessionNumber()
			+ "-index.htm";
	}

	private LocalDateTime now() {
		return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
	}
}
