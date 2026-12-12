package com.ssafy.etf.riskprofile;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Predicate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.riskprofile.RiskProfileMetricsResponse.RiskProfileCompletionResponse;
import com.ssafy.etf.riskprofile.RiskProfileMetricsResponse.RiskProfileConversionResponse;
import com.ssafy.etf.riskprofile.RiskProfileMetricsResponse.RiskProfileShareConversionResponse;

/**
 * 지표 이벤트로 기간의 테스트 완료율과 공유 전환율을 계산한다 (MVP-T11 보충). 이벤트 횟수 기준이고 사람 단위로 묶지 않는다.
 */
@Service
public class RiskProfileMetricsService {

	/** 기간의 날짜는 한국 날짜다. 이벤트 시각은 UTC로 저장돼 있다 */
	private static final ZoneId KST = ZoneId.of("Asia/Seoul");
	private static final String SHARE = "share";
	private static final String COPY = "copy";

	private final RiskProfileEventMapper riskProfileEventMapper;
	private final Clock clock;

	public RiskProfileMetricsService(RiskProfileEventMapper riskProfileEventMapper, Clock clock) {
		this.riskProfileEventMapper = riskProfileEventMapper;
		this.clock = clock;
	}

	/**
	 * 분자와 분모를 같은 기간 {@code from}~{@code to}(한국 날짜, 양끝 포함)로 센다. 유입 채널이 없거나 모르는 공유 화면 조회와
	 * 공유 화면에서 온 시작은 전체에만 든다.
	 *
	 * @throws BusinessException {@code from}이 {@code to}보다 늦거나, {@code from} 0시가 보관 기간(90일) 앞이면
	 *         {@code INVALID_INPUT}. 보관 기간 앞의 이벤트는 정리돼 집계가 줄어 있을 수 있다
	 */
	@Transactional(readOnly = true)
	public RiskProfileMetricsResponse calculate(LocalDate from, LocalDate to) {
		if (from.isAfter(to)) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "시작일이 종료일보다 늦습니다.");
		}
		LocalDateTime retentionStart = LocalDateTime.ofInstant(
			clock.instant().minus(RiskProfileEventService.RETENTION), ZoneOffset.UTC);
		if (!utc(from).isAfter(retentionStart)) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "보관 기간(90일)보다 앞선 기간입니다.");
		}
		List<RiskProfileEventCount> counts = riskProfileEventMapper.countMetricEvents(utc(from),
			utc(to.plusDays(1)));
		long starts = sum(counts, c -> RiskProfileEvent.TEST_START.equals(c.eventType()));
		long reached = sum(counts, c -> RiskProfileEvent.RESULT_REACHED.equals(c.eventType()));
		RiskProfileShareConversionResponse conversion = new RiskProfileShareConversionResponse(
			conversion(counts, null), conversion(counts, SHARE), conversion(counts, COPY));
		return new RiskProfileMetricsResponse(from, to, RiskProfileCompletionResponse.of(starts, reached), conversion);
	}

	/** @param channel 유입 채널. null이면 전체 */
	private static RiskProfileConversionResponse conversion(List<RiskProfileEventCount> counts, String channel) {
		Predicate<RiskProfileEventCount> inChannel = c -> channel == null || channel.equals(c.channel());
		long views = sum(counts, inChannel.and(c -> RiskProfileEvent.SHARE_VIEW.equals(c.eventType())));
		long starts = sum(counts, inChannel.and(c -> RiskProfileEvent.TEST_START.equals(c.eventType())
			&& SHARE.equals(c.entryPath())));
		return RiskProfileConversionResponse.of(views, starts);
	}

	private static long sum(List<RiskProfileEventCount> counts, Predicate<RiskProfileEventCount> filter) {
		return counts.stream().filter(filter).mapToLong(RiskProfileEventCount::count).sum();
	}

	private static LocalDateTime utc(LocalDate kstDate) {
		return LocalDateTime.ofInstant(kstDate.atStartOfDay(KST).toInstant(), ZoneOffset.UTC);
	}
}
