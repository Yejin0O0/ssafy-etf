package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchStatus;

/**
 * DART 공시 수집({@code DART_COLLECT}, data-pipeline.md 'ETF 소식 수집').
 * <ol>
 *   <li>대상을 다시 판정한다. 연결 행이 없는 후보가 있으면 고유번호 목록을 한 번 다시 받는다.</li>
 *   <li>마지막 성공 날짜(없으면 7일 전)부터 오늘까지(최대 14일) 주요사항보고서(B)·거래소공시(I) 목록을 받아 대상 기업과 받는 유형만 남긴다.</li>
 *   <li>거슬러 받기: 새로 대상이 된 기업은 고유번호를 넣어 최근 7일을 한 번 더 받는다. 성공하면 플래그를 끈다.
 *   첫 수집(상태 행 없음)은 날짜별로 7일을 받으므로 거슬러 받지 않고 국내 기업의 플래그만 끈다.</li>
 *   <li>모두 성공하면 출처 상태를 갱신한다. 실패하면 상태를 그대로 두어 다음 실행이 그 날짜부터 다시 받는다.</li>
 * </ol>
 * 받은 공시는 접수번호 순으로 처리해 정정 공시보다 원 공시를 먼저 넣는다.
 */
@Service
public class DartCollectService {

	private static final Logger log = LoggerFactory.getLogger(DartCollectService.class);

	/** 주요사항보고서(유상증자·합병·분할)와 거래소공시(실적·매매거래정지·상장폐지) */
	static final List<String> DISCLOSURE_TYPES = List.of("B", "I");
	static final String VIEWER_URL = "https://dart.fss.or.kr/dsaf001/main.do?rcpNo=";
	/** 표에 없는 예외로 끝난 수집의 사유 앞부분. 예외 종류를 붙인다 */
	static final String UNEXPECTED_FAILURE = "작업 예외로 중단: ";

	private final DartClient client;
	private final UpdateCaller caller;
	private final UpdateTargetService targetService;
	private final UpdateCompanyMapper companyMapper;
	private final UpdateItemMapper itemMapper;
	private final UpdateItemWriter writer;
	private final UpdateSourceStateMapper stateMapper;
	private final UpdateCollectCompletion completion;
	private final Clock clock;

	public DartCollectService(DartClient client,
		@Qualifier(UpdateConfig.DART_CALLER)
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
		Counter counter = new Counter();
		try {
			targetService.judge(CompanyMarket.KR, true);
			UpdateSourceState state = stateMapper.find(UpdateSource.DART);
			UpdateWindow window = UpdateWindow.of(clock, state);
			Map<String, UpdateCompany> targets = companyMapper.findTargets(CompanyMarket.KR).stream()
				.filter(company -> company.corpCode() != null)
				.collect(Collectors.toMap(UpdateCompany::corpCode, Function.identity(), (a, b) -> a));
			process(fetch(window.from(), window.to(), null), targets, window, counter);
			// 첫 수집은 날짜별로 7일을 받으므로 거슬러 받지 않는다. 플래그는 수집 전체가 성공한 뒤 출처 상태와 함께 끈다
			List<Long> backfilled = state == null ? List.of() : backfill(targets, window, counter);
			completion.complete(UpdateSource.DART, CompanyMarket.KR, state == null, backfilled, now(), window.to());
			log.info("DART 공시 수집 성공: from={}, to={}, matched={}, saved={}", window.from(), window.to(),
				counter.matched, counter.saved);
			return BatchResult.success(counter.matched, counter.saved, 0);
		} catch (UpdateCallException e) {
			log.warn("DART 공시 수집 실패: type={}, reason={}", e.errorType(), e.getMessage());
			return new BatchResult(BatchStatus.FAILED, counter.matched, counter.saved, null, e.errorType(),
				e.getMessage());
		} catch (RuntimeException e) {
			// DB 오류 같은 예외도 그때까지 센 건수와 함께 실패로 남기고, 이어서 SEC 수집이 돌게 한다.
			// 사유에는 예외 종류만 남긴다(메시지에 DB 원본 값이 있을 수 있다, Issue #240)
			log.error("DART 공시 수집 예외로 중단", e);
			return new BatchResult(BatchStatus.FAILED, counter.matched, counter.saved, null, null,
				UNEXPECTED_FAILURE + e.getClass().getSimpleName());
		}
	}

	/** 거슬러 받기를 마친 연결 행 id */
	private List<Long> backfill(Map<String, UpdateCompany> targets, UpdateWindow window, Counter counter) {
		List<Long> done = new ArrayList<>();
		for (UpdateCompany company : companyMapper.findBackfillTargets(CompanyMarket.KR)) {
			if (company.corpCode() != null) {
				process(fetch(window.recentStart(), window.today(), company.corpCode()), targets, window, counter);
				log.info("DART 거슬러 받기 성공: companyId={}", company.id());
			}
			done.add(company.id());
		}
		return done;
	}

	private List<DartDisclosure> fetch(LocalDate from, LocalDate to, String corpCode) {
		List<DartDisclosure> all = new ArrayList<>();
		for (String type : DISCLOSURE_TYPES) {
			int page = 1;
			int totalPage;
			do {
				DartListQuery query = new DartListQuery(from, to, type, corpCode, page);
				DartListPage result = caller.call("list", () -> DartResponses.parseList(client.list(query)));
				all.addAll(result.disclosures());
				totalPage = result.totalPage();
				page++;
			} while (page <= totalPage);
		}
		return all;
	}

	private void process(List<DartDisclosure> disclosures, Map<String, UpdateCompany> targets, UpdateWindow window,
		Counter counter) {
		// 정정 공시는 원 공시를 모두 저장한 뒤에 처리한다. 같은 응답에 원 공시 후보가 둘 있으면 잇지 않아야 한다
		List<DartDisclosure> sorted = disclosures.stream()
			.sorted(Comparator
				.comparing((DartDisclosure disclosure) -> DartReportType.isCorrection(disclosure.reportName()))
				.thenComparing(DartDisclosure::receiptNo))
			.toList();
		for (DartDisclosure disclosure : sorted) {
			UpdateCompany company = targets.get(disclosure.corpCode());
			Optional<UpdateType> type = DartReportType.classify(disclosure.reportName());
			if (company == null || type.isEmpty()) {
				continue;
			}
			counter.matched++;
			// 저장 때도 중복을 확인하지만, 여기서 먼저 보면 이미 받은 공시의 원문 호출을 건너뛴다
			if (itemMapper.exists(UpdateSource.DART, disclosure.receiptNo())) {
				continue;
			}
			if (save(disclosure, type.get(), company, window)) {
				counter.saved++;
			}
		}
	}

	private boolean save(DartDisclosure disclosure, UpdateType type, UpdateCompany company, UpdateWindow window) {
		boolean stale = window.isStale(disclosure.receiptDate());
		boolean correction = DartReportType.isCorrection(disclosure.reportName());
		// 해설하지 않는 지난 공시는 원문이 필요 없다. 정정 공시는 원 공시를 찾으려고 원문을 읽는다
		Optional<DartDocument> document = stale && !correction ? Optional.empty() : document(disclosure.receiptNo());
		Long corrects = correction ? findOriginal(company, disclosure, document) : null;
		String excerpt = stale ? null : document.map(DartDocument::excerpt).orElse(null);
		NewUpdateItem item = new NewUpdateItem(UpdateSource.DART, disclosure.receiptNo(), type,
			disclosure.reportName().strip(), disclosure.receiptDate(), null, VIEWER_URL + disclosure.receiptNo(),
			company.id(), corrects, correction, stale ? UpdateStatus.SKIPPED : UpdateStatus.COLLECTED);
		return writer.save(item, excerpt);
	}

	/**
	 * 원문 하나를 받는다. 원문 하나가 읽히지 않는 것(④)은 그 공시만 발췌 없이 저장하고 수집은 이어 간다. 상태를 넘기지 못하면 다음 실행이 같은
	 * 공시에서 또 멈추기 때문이다. 키·호출 오류(①③)는 작업을 멈춘다.
	 */
	private Optional<DartDocument> document(String receiptNo) {
		try {
			Optional<byte[]> zip = caller.call("document",
				() -> DartResponses.documentZip(client.document(receiptNo)));
			return zip.map(DartDocumentExtractor::extract);
		} catch (UpdateCallException e) {
			if (e.errorType() != BatchErrorType.VALIDATION) {
				throw e;
			}
			log.warn("DART 원문을 읽지 못해 발췌 없이 저장한다: receiptNo={}, reason={}", receiptNo, e.getMessage());
			return Optional.empty();
		}
	}

	/** 같은 기업, 말머리를 뗀 같은 보고서명, 최초제출일과 같은 접수일인 원 공시가 하나일 때만 잇는다 */
	private Long findOriginal(UpdateCompany company, DartDisclosure disclosure, Optional<DartDocument> document) {
		Optional<LocalDate> originalDate = document.flatMap(DartDocument::originalFilingDate);
		if (originalDate.isEmpty()) {
			return null;
		}
		String name = DartReportType.normalizedName(disclosure.reportName());
		List<UpdateItemRef> candidates = itemMapper.findDartItemsOn(company.id(), originalDate.get()).stream()
			.filter(ref -> !ref.isCorrection() && DartReportType.normalizedName(ref.title()).equals(name))
			.toList();
		return candidates.size() == 1 ? candidates.getFirst().id() : null;
	}

	private LocalDateTime now() {
		return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
	}

	private static final class Counter {
		private int matched;
		private int saved;
	}
}
