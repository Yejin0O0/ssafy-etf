package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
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
 * 기준금리 소식 수집({@code BOK_RATE}, data-pipeline.md 'ETF 소식 수집', Issue #350).
 * <ol>
 *   <li>ECOS 일별 기준금리를 받는다. 출처 상태가 없는 처음 한 번은 전체({@value #ECOS_FIRST_DATE_TEXT}부터), 그 뒤로는 마지막 성공 날짜
 *   {@value #LOOKBACK_DAYS}일 전부터 오늘까지다.</li>
 *   <li>마지막 성공 날짜 다음 날부터(처음에는 일정 시드의 가장 이른 결정일부터) 날마다 전날 값과 비교한다. 결정일이면 인상·인하·동결 소식을 만들고,
 *   일정에 없는 날 값이 바뀌었으면 그날로 소식을 만들고 일정 시드를 고치라는 오류 로그를 남긴다.</li>
 *   <li>받은 값의 마지막 날짜를 출처 상태에 남긴다. 결정일 값이 아직 없으면 그 날짜 앞에서 멈추므로 다음 실행이 다시 본다.</li>
 * </ol>
 * 소식은 템플릿 해설과 함께 {@code EXPLAINED}로 쓴다. 다시 받아도 결정일이 출처 키라 행이 늘지 않는다.
 */
@Service
public class BokRateCollectService {

	private static final Logger log = LoggerFactory.getLogger(BokRateCollectService.class);

	static final String ECOS_FIRST_DATE_TEXT = "1999-05-06";
	/** ECOS 일별 기준금리의 첫 날(updates-sources.md 5절) */
	static final LocalDate ECOS_FIRST_DATE = LocalDate.parse(ECOS_FIRST_DATE_TEXT);
	/** 이어 받을 때 전날 값을 함께 받으려고 마지막 성공 날짜 앞으로 더 받는 날 수 */
	static final int LOOKBACK_DAYS = 7;
	/** 표에 없는 예외로 끝난 수집의 사유 앞부분. 예외 종류를 붙인다 */
	static final String UNEXPECTED_FAILURE = "작업 예외로 중단: ";

	private final EcosClient client;
	private final UpdateCaller caller;
	private final BokRateMeetingMapper meetingMapper;
	private final TemplateUpdateWriter writer;
	private final UpdateSourceStateMapper stateMapper;
	private final Clock clock;

	public BokRateCollectService(EcosClient client,
		@Qualifier(BokRateConfig.ECOS_CALLER)
		UpdateCaller caller, BokRateMeetingMapper meetingMapper, TemplateUpdateWriter writer,
		UpdateSourceStateMapper stateMapper, Clock clock) {
		this.client = client;
		this.caller = caller;
		this.meetingMapper = meetingMapper;
		this.writer = writer;
		this.stateMapper = stateMapper;
		this.clock = clock;
	}

	public BatchResult collect() {
		int found = 0;
		int saved = 0;
		try {
			List<BokRateMeeting> meetings = meetingMapper.findAll();
			if (meetings.isEmpty()) {
				log.error("금통위 결정회의 일정(bok_rate_meeting)이 비어 기준금리 소식을 만들지 않는다. 일정 시드를 넣는다");
				return BatchResult.failed(null, "금통위 일정 시드가 없다");
			}
			Map<LocalDate, BokRateMeeting> byDate = meetings.stream()
				.collect(Collectors.toMap(BokRateMeeting::meetingDate, Function.identity()));
			UpdateSourceState state = stateMapper.find(UpdateSource.BOK);
			LocalDate today = clock.instant().atZone(UpdateWindow.KOREA).toLocalDate();
			LocalDate from = state == null ? ECOS_FIRST_DATE : state.lastSuccessDate().minusDays(LOOKBACK_DAYS);
			// 판정은 시드의 가장 이른 결정일보다 앞으로 가지 않는다(첫 실행이 그보다 앞 날짜로 상태를 남겨도)
			LocalDate firstMeeting = meetings.getFirst().meetingDate();
			LocalDate scanFrom = state == null || state.lastSuccessDate().isBefore(firstMeeting)
				? firstMeeting
				: state.lastSuccessDate().plusDays(1);
			List<EcosResponses.BaseRate> rates = caller.call("StatisticSearch",
				() -> EcosResponses.parseBaseRates(client.baseRates(from, today)));
			LocalDate lastDate = judgedUntil(rates, scanFrom);
			for (int i = 1; i < rates.size(); i++) {
				EcosResponses.BaseRate previous = rates.get(i - 1);
				EcosResponses.BaseRate current = rates.get(i);
				if (current.date().isAfter(lastDate)) {
					break;
				}
				if (current.date().isBefore(scanFrom)) {
					continue;
				}
				BokRateMeeting meeting = byDate.get(current.date());
				boolean changed = current.value().compareTo(previous.value()) != 0;
				if (meeting == null && !changed) {
					continue;
				}
				found++;
				boolean created = writer.save(BokRateTemplate.update(current.date(), previous.value(),
					current.value(), meeting == null ? null : meeting.statementUrl(), meeting != null));
				if (created) {
					saved++;
					if (meeting == null) {
						log.error("기준금리가 금통위 일정에 없는 날 바뀌었다. 소식은 만들었고 일정 시드(bok_rate_meeting)를 고친다: date={}",
							current.date());
					}
				}
			}
			if (lastDate == null && state == null) {
				return BatchResult.failed(BatchErrorType.NOT_REFLECTED, "ECOS 기준금리 값이 없다");
			}
			LocalDate lastSuccessDate = state == null || (lastDate != null && lastDate.isAfter(state.lastSuccessDate()))
				? lastDate
				: state.lastSuccessDate();
			int relinked = meetingMapper.syncStatementUrls(now());
			if (relinked > 0) {
				log.info("나중에 채운 결정문 링크로 기준금리 소식 원문 링크를 바꿨습니다: count={}", relinked);
			}
			stateMapper.upsert(UpdateSource.BOK, now(), lastSuccessDate);
			log.info("기준금리 수집 성공: from={}, to={}, lastDate={}, found={}, saved={}", from, today, lastSuccessDate,
				found, saved);
			return BatchResult.success(found, saved, 0);
		} catch (UpdateCallException e) {
			log.warn("기준금리 수집 실패: type={}, reason={}", e.errorType(), e.getMessage());
			return new BatchResult(BatchStatus.FAILED, found, saved, null, e.errorType(), e.getMessage());
		} catch (RuntimeException e) {
			// 사유에는 예외 종류만 남긴다(메시지에 DB 원본 값이 있을 수 있다)
			log.error("기준금리 수집 예외로 중단", e);
			return new BatchResult(BatchStatus.FAILED, found, saved, null, null,
				UNEXPECTED_FAILURE + e.getClass().getSimpleName());
		}
	}

	/**
	 * 빠짐없이 판정할 수 있는 마지막 날짜. ECOS 기준금리 일별 값은 주말·휴일도 날마다 있으므로, 판정 범위에서 날짜가 처음 끊기는 곳의 바로 앞 날짜까지다(결정일 값이나
	 * 그 전날 값이 빠진 경우 모두). 끊긴 곳을 지나 출처 상태를 옮기면 다음 실행의 판정 범위에서 벗어나 그 날이 영영 소식이 되지 않거나 엉뚱한 전날 값으로 판정된다.
	 * 판정 시작일 앞 값이 없으면 판정 시작일 전날이다. 끊긴 곳이 없으면 받은 마지막 날짜다. 받은 값이 없으면 {@code null}
	 */
	static LocalDate judgedUntil(List<EcosResponses.BaseRate> rates, LocalDate scanFrom) {
		if (rates.isEmpty()) {
			return null;
		}
		for (int i = 0; i < rates.size(); i++) {
			LocalDate date = rates.get(i).date();
			if (date.isBefore(scanFrom)) {
				continue;
			}
			if (i == 0) {
				// 판정 시작일 앞 값이 하나도 없으면(응답 앞부분이 빠짐) 아무 날도 판정하지 않는다
				return scanFrom.minusDays(1);
			}
			LocalDate previous = rates.get(i - 1).date();
			if (!previous.plusDays(1).equals(date)) {
				return previous;
			}
		}
		return rates.getLast().date();
	}

	private LocalDateTime now() {
		return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
	}
}
