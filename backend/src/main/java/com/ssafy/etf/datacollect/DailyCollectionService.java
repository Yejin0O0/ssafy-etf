package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 일상 수집 한 번 (data-pipeline.md 실행 방식과 일상 수집, Issue #240). 목표 거래일 T를 누락분 채우기 → KRX → 상장폐지일 조회 → ETFro →
 * 위험 수준 계산 → 공개 순서로 처리한다. 수동 갱신(ADMIN 배치 API)과 자동 실행이 같은 진입점을 부르고, 공통 실행 잠금 안에서 부른다.
 * <ul>
 *   <li>누락분 채우기는 T의 공개 여부와 따로 늘 확인한다. 과거 시세만 채우고 준비 테이블은 바꾸지 않는다.</li>
 *   <li>더 늦은 KRX 일상 수집 이력이나 공개 기준일이 있으면 누락분 채우기 후 종료한다.</li>
 *   <li>T가 이미 공개됐으면 끝낸다. 이미 {@code SUCCESS}인 수집은 다시 부르지 않는다. 특히 {@code KRX_DAILY}는 상장폐지 감지가 기준일이 늘어나기만
 *       한다는 전제를 쓰므로 성공한 기준일을 다시 받지 않는다(PR #227 리뷰).</li>
 *   <li>위험 수준은 공개 전이면 이미 성공했어도 다시 계산한다. 앞선 계산 뒤에 누락분 채우기가 지난 시세를 채웠을 수 있고, 준비 테이블에만 쓰므로 다시
 *       해도 된다.</li>
 *   <li>상장폐지일 조회(Issue #258)는 KRX 단계가 {@code SUCCESS}면 매번 부른다. 이력이 없고 공개 조건이 아니라서 예외로 끝나도 다음 단계로
 *       넘어간다. 못 찾은 종목은 다음 실행에서 다시 찾는다.</li>
 *   <li>앞 단계가 {@code SUCCESS}가 아니면 뒤 단계를 부르지 않는다. 공개 조건을 채울 수 없고, 다음 실행이 작업별 이력에 따라 이어 받는다.</li>
 * </ul>
 * 목표 거래일은 호출하는 쪽이 요청 시점의 직전 거래일로 정한다. 지난 기준일을 받는 진입점을 따로 두지 않는다.
 */
@Service
public class DailyCollectionService {

	private static final Logger log = LoggerFactory.getLogger(DailyCollectionService.class);

	private final KrxBackfillService backfillService;
	private final KrxDailyPriceService krxService;
	private final EtfroCollectionService etfroService;
	private final DelistedDateCollectionService delistedDateService;
	private final RiskCalcService riskCalcService;
	private final DailyPublishService publishService;
	private final BatchRunLogMapper runLogMapper;
	private final DelistingDetectionMapper detectionMapper;
	private final DailyPublishMapper publishMapper;

	public DailyCollectionService(KrxBackfillService backfillService, KrxDailyPriceService krxService,
		EtfroCollectionService etfroService, DelistedDateCollectionService delistedDateService,
		RiskCalcService riskCalcService, DailyPublishService publishService, BatchRunLogMapper runLogMapper,
		DelistingDetectionMapper detectionMapper, DailyPublishMapper publishMapper) {
		this.backfillService = backfillService;
		this.krxService = krxService;
		this.etfroService = etfroService;
		this.delistedDateService = delistedDateService;
		this.riskCalcService = riskCalcService;
		this.publishService = publishService;
		this.runLogMapper = runLogMapper;
		this.detectionMapper = detectionMapper;
		this.publishMapper = publishMapper;
	}

	/**
	 * @param target 목표 거래일 T
	 */
	public void run(BatchRunContext context, LocalDate target) {
		List<LocalDate> backfilled = backfillService.fillMissing(context, target);
		if (!backfilled.isEmpty() && backfillService.authFailed(backfilled.getLast())) {
			// 같은 키로 목표 거래일을 부르지 않는다(재시도 표 ③). 키를 고친 뒤 수동 갱신한다
			log.warn("누락분 채우기가 KRX ③ 인증·요청 오류로 끝나 일상 수집을 멈춘다: target={}", target);
			return;
		}
		LocalDate latestKrx = detectionMapper.findLatestDailyBaseDate();
		LocalDate published = publishMapper.findPublishedBaseDate();
		if ((latestKrx != null && target.isBefore(latestKrx)) || (published != null && target.isBefore(published))) {
			log.info("더 늦은 수집 이력이나 공개 기준일이 있어 일상 수집을 건너뛴다: target={}, latestKrx={}, published={}",
				target, latestKrx, published);
			return;
		}
		if (succeeded(BatchJob.DAILY_PUBLISH, target)) {
			log.info("목표 거래일이 이미 공개돼 일상 수집을 끝낸다: target={}", target);
			return;
		}
		if (!succeeded(BatchJob.KRX_DAILY, target)
			&& !proceeds(BatchJob.KRX_DAILY, target, krxService.collect(context, target, BatchJob.KRX_DAILY))) {
			return;
		}
		lookUpDelistedDates(target);
		if (!proceeds(BatchJob.ETFRO_DAILY, target, etfroService.collect(context, target))) {
			return;
		}
		// 이미 성공했어도 공개 전이면 다시 계산한다. 이번 실행의 누락분 채우기가 지난 시세를 새로 채웠을 수 있다
		if (!proceeds(BatchJob.RISK_CALC, target, riskCalcService.calculate(context, target))) {
			return;
		}
		DailyPublishService.Outcome outcome = publishService.publish(context, target);
		log.info("일상 수집 끝: target={}, publish={}", target, outcome);
	}

	/** 상장폐지일 조회는 공개 조건이 아니다. 실패해도 ETFro 수집·공개를 막지 않는다 */
	private void lookUpDelistedDates(LocalDate target) {
		try {
			delistedDateService.collect(target);
		} catch (RuntimeException e) {
			if (Thread.currentThread().isInterrupted()) {
				// 서버 종료 등으로 대기가 인터럽트되면 다음 단계로 넘어가지 않고 실행을 멈춘다
				throw e;
			}
			log.warn("상장폐지일 조회가 실패했다. 다음 실행에서 다시 찾는다: target={}, cause={}", target,
				e.getClass().getSimpleName());
		}
		// 호출 중 인터럽트는 ①로 바뀌어 정상 반환될 수 있다. 예외가 없어도 인터럽트 상태면 다음 단계로 넘어가지 않는다
		if (Thread.currentThread().isInterrupted()) {
			throw new IllegalStateException("상장폐지일 조회 중 인터럽트");
		}
	}

	private boolean proceeds(BatchJob job, LocalDate target, BatchStatus status) {
		if (status == BatchStatus.SUCCESS) {
			return true;
		}
		log.warn("작업이 성공하지 않아 일상 수집을 멈춘다. 다음 실행이 이력에 따라 이어 받는다: job={}, target={}, status={}", job, target,
			status);
		return false;
	}

	private boolean succeeded(BatchJob job, LocalDate baseDate) {
		BatchRunLog runLog = runLogMapper.find(job, baseDate);
		return runLog != null && runLog.status() == BatchStatus.SUCCESS;
	}
}
