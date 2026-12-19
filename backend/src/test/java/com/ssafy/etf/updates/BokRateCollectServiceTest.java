package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.datacollect.BatchResult;
import com.ssafy.etf.datacollect.BatchStatus;
import com.ssafy.etf.support.MutableClock;

/**
 * 기준금리 소식 수집 ({@code BOK_RATE}, data-pipeline.md 'ETF 소식 수집', updates-content.md 2절, Issue #350).
 * ECOS는 가짜 응답이고 날짜(2097년)와
 * 금리 값은 가짜다.
 */
class BokRateCollectServiceTest {

	private static final LocalDate HOLD_DAY = LocalDate.of(2097, 1, 15);
	private static final LocalDate RAISE_DAY = LocalDate.of(2097, 2, 25);
	private static final LocalDate TODAY = LocalDate.of(2097, 3, 6);

	private final FakeEcosClient ecos = new FakeEcosClient();
	private final FakeUpdateItemMapper items = new FakeUpdateItemMapper();
	private final FakeTemplateUpdateMapper explanations = new FakeTemplateUpdateMapper();
	private final FakeUpdateSourceStateMapper states = new FakeUpdateSourceStateMapper();
	private final List<BokRateMeeting> meetings = new ArrayList<>();
	/** 2097-03-06 10:00 한국 시각 */
	private final MutableClock clock = new MutableClock(Instant.parse("2097-03-06T01:00:00Z"));

	private BokRateCollectService service;
	private int syncCalls;

	@BeforeEach
	void setUp() {
		UpdateCaller caller = new UpdateCaller("ECOS", Duration.ZERO, Duration.ZERO, Duration::isZero);
		BokRateMeetingMapper meetingMapper = new BokRateMeetingMapper() {
			@Override
			public List<BokRateMeeting> findAll() {
				return meetings;
			}

			@Override
			public void upsertAll(List<BokRateMeeting> seed) {
				throw new UnsupportedOperationException();
			}

			@Override
			public int deleteFutureExcept(LocalDate today, List<BokRateMeeting> seed) {
				throw new UnsupportedOperationException();
			}

			@Override
			public int syncStatementUrls(java.time.LocalDateTime now) {
				syncCalls++;
				return 0;
			}
		};
		service = new BokRateCollectService(ecos, caller, meetingMapper,
			new TemplateUpdateWriter(items, explanations, clock), states, clock);
		meetings.add(new BokRateMeeting(HOLD_DAY, null));
		meetings.add(new BokRateMeeting(RAISE_DAY, "https://www.bok.or.kr/portal/bbs/P0000559/view.do?nttId=1"));
		ecos.fill(LocalDate.of(2096, 12, 1), RAISE_DAY.minusDays(1), "2.5");
		ecos.fill(RAISE_DAY, TODAY, "2.75");
	}

	@Test
	@DisplayName("결정일 값이 전날과 같으면 동결, 오르면 인상 소식이 하나씩 생기고 템플릿 문구와 이전·이후 값이 맞다")
	void createsHoldAndRaiseUpdates() {
		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.SUCCESS);
		FakeUpdateItemMapper.Row hold = items.find(UpdateSource.BOK, "2097-01-15");
		assertThat(hold.item().title()).isEqualTo("한국은행 기준금리 동결 (연 2.50%)");
		assertThat(hold.item().targetKind()).isEqualTo(UpdateTargetKind.MARKET);
		assertThat(hold.item().status()).isEqualTo(UpdateStatus.EXPLAINED);
		assertThat(hold.item().publishedDate()).isEqualTo(HOLD_DAY);
		assertThat(hold.item().sourceUrl()).isEqualTo(BokRateTemplate.BASE_RATE_PAGE);
		assertThat(explanations.explanations.get(hold.id())).contains("한국은행이 기준금리를 연 2.50%로 그대로 두었어요.")
			.contains("결정일: 2097년 1월 15일").contains("\"term\":\"기준금리\"");

		FakeUpdateItemMapper.Row raise = items.find(UpdateSource.BOK, "2097-02-25");
		assertThat(raise.item().title()).isEqualTo("한국은행 기준금리 인상 (연 2.50% → 연 2.75%)");
		assertThat(raise.item().sourceUrl()).isEqualTo("https://www.bok.or.kr/portal/bbs/P0000559/view.do?nttId=1");
		assertThat(raise.item().payload()).contains("\"decision\":\"RAISE\"").contains("\"before\":\"2.50\"")
			.contains("\"after\":\"2.75\"");
		assertThat(explanations.explanations.get(raise.id()))
			.contains("한국은행이 기준금리를 연 2.50%에서 연 2.75%로 올렸어요.");
		assertThat(items.rows).hasSize(2);
		assertThat(states.find(UpdateSource.BOK).lastSuccessDate()).isEqualTo(TODAY);
	}

	@Test
	@DisplayName("성공한 실행은 나중에 채운 결정문 링크를 기존 소식에 맞춘다")
	void syncsStatementUrlsOnSuccess() {
		service.collect();

		assertThat(syncCalls).isEqualTo(1);
	}

	@Test
	@DisplayName("값이 내리면 인하 소식이다")
	void createsCutUpdate() {
		ecos.fill(RAISE_DAY, TODAY, "2.25");

		service.collect();

		FakeUpdateItemMapper.Row cut = items.find(UpdateSource.BOK, "2097-02-25");
		assertThat(cut.item().title()).isEqualTo("한국은행 기준금리 인하 (연 2.50% → 연 2.25%)");
		assertThat(explanations.explanations.get(cut.id())).contains("한국은행이 기준금리를 연 2.50%에서 연 2.25%로 내렸어요.");
	}

	@Test
	@DisplayName("처음 한 번은 전체 일별 값을 받고, 그 뒤로는 마지막 성공 날짜 앞뒤의 최근 구간만 받는다")
	void fetchesAllOnceThenRecentRange() {
		service.collect();
		service.collect();

		assertThat(ecos.calls.get(0)).containsExactly(BokRateCollectService.ECOS_FIRST_DATE, TODAY);
		assertThat(ecos.calls.get(1)).containsExactly(TODAY.minusDays(BokRateCollectService.LOOKBACK_DAYS), TODAY);
	}

	@Test
	@DisplayName("결정일 값이 아직 없으면 소식이 생기지 않고, 값이 들어온 다음 실행에서 생긴다")
	void waitsForMeetingValueUntilNextRun() {
		ecos.rates.tailMap(RAISE_DAY, true).clear();

		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2097-02-25")).isNull();
		assertThat(states.find(UpdateSource.BOK).lastSuccessDate()).isEqualTo(RAISE_DAY.minusDays(1));

		ecos.fill(RAISE_DAY, TODAY, "2.75");
		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2097-02-25").item().title()).contains("인상");
	}

	@Test
	@DisplayName("결정일 값만 빠지고 뒤 날짜 값이 오면 결정일 전날까지만 판정하고, 결정일 값이 들어온 다음 실행에서 소식이 생긴다")
	void stopsBeforeMissingMeetingValue() {
		ecos.rates.remove(RAISE_DAY);

		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2097-02-25")).isNull();
		assertThat(items.find(UpdateSource.BOK, "2097-02-26")).isNull();
		assertThat(states.find(UpdateSource.BOK).lastSuccessDate()).isEqualTo(RAISE_DAY.minusDays(1));

		ecos.fill(RAISE_DAY, RAISE_DAY, "2.75");
		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2097-02-25").item().title()).contains("인상");
		assertThat(states.find(UpdateSource.BOK).lastSuccessDate()).isEqualTo(TODAY);
	}

	@Test
	@DisplayName("이어 받은 응답의 앞부분이 빠지면 아무 날도 판정하지 않고 출처 상태를 그대로 둔다")
	void keepsStateWhenLeadingValuesAreMissing() {
		ecos.rates.headMap(RAISE_DAY, true).clear();
		ecos.fill(LocalDate.of(2096, 12, 1), RAISE_DAY.minusDays(1), "2.5");
		ecos.rates.tailMap(RAISE_DAY, true).clear();
		service.collect();
		LocalDate saved = states.find(UpdateSource.BOK).lastSuccessDate();
		ecos.rates.clear();
		ecos.fill(RAISE_DAY.plusDays(2), TODAY, "2.75");

		service.collect();

		assertThat(states.find(UpdateSource.BOK).lastSuccessDate()).isEqualTo(saved);
		ecos.fill(LocalDate.of(2096, 12, 1), RAISE_DAY.minusDays(1), "2.5");
		ecos.fill(RAISE_DAY, RAISE_DAY.plusDays(1), "2.75");
		service.collect();
		assertThat(items.find(UpdateSource.BOK, "2097-02-25").item().title()).contains("인상");
	}

	@Test
	@DisplayName("출처 상태가 시드의 첫 결정일보다 앞이어도 그 앞의 금리 변동은 판정하지 않는다")
	void neverJudgesBeforeFirstSeededMeeting() {
		ecos.fill(LocalDate.of(2096, 12, 20), HOLD_DAY.minusDays(1), "2.25");
		ecos.fill(LocalDate.of(2096, 12, 1), LocalDate.of(2096, 12, 19), "2.0");
		states.upsert(UpdateSource.BOK, LocalDateTime.of(2096, 12, 2, 0, 0), LocalDate.of(2096, 12, 10));

		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2096-12-20")).isNull();
		assertThat(items.find(UpdateSource.BOK, "2097-01-15")).isNotNull();
	}

	@Test
	@DisplayName("결정일 전날 값만 빠지면 더 오래된 값으로 판정하지 않고 그 앞날까지만 판정한다")
	void stopsBeforeMissingPreviousDayValue() {
		ecos.rates.remove(RAISE_DAY.minusDays(1));

		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2097-02-25")).isNull();
		assertThat(states.find(UpdateSource.BOK).lastSuccessDate()).isEqualTo(RAISE_DAY.minusDays(2));

		ecos.fill(RAISE_DAY.minusDays(1), RAISE_DAY.minusDays(1), "2.5");
		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2097-02-25").item().title()).contains("인상");
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	@DisplayName("일정에 없는 날 값이 바뀌면 그날로 소식을 만들고 일정 시드를 고치라는 오류 로그를 남긴다")
	void createsUpdateAndErrorLogForOffScheduleChange(CapturedOutput output) {
		LocalDate offSchedule = LocalDate.of(2097, 3, 2);
		ecos.fill(offSchedule, TODAY, "3.00");

		service.collect();

		assertThat(items.find(UpdateSource.BOK, "2097-03-02").item().title())
			.isEqualTo("한국은행 기준금리 인상 (연 2.75% → 연 3.00%)");
		assertThat(output).contains("ERROR").contains("bok_rate_meeting").contains("2097-03-02");
	}

	@Test
	@DisplayName("같은 작업을 두 번 돌려도 소식 수가 늘지 않는다")
	void doesNotDuplicateOnRerun() {
		service.collect();
		states.rows.clear();

		service.collect();

		assertThat(items.rows).hasSize(2);
		assertThat(explanations.explanations).hasSize(2);
	}

	@Test
	@DisplayName("ECOS 호출이 실패하면 실패로 남기고 출처 상태를 넘기지 않는다")
	void keepsStateWhenEcosFails() {
		states.upsert(UpdateSource.BOK, LocalDateTime.of(2097, 3, 1, 9, 0), LocalDate.of(2097, 3, 1));
		ecos.failure = new UpdateCallException(BatchErrorType.AUTH_REQUEST, "ECOS 인증키 오류(INFO-100)");

		BatchResult result = service.collect();

		assertThat(result.status()).isEqualTo(BatchStatus.FAILED);
		assertThat(result.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST);
		assertThat(states.find(UpdateSource.BOK).lastSuccessDate()).isEqualTo(LocalDate.of(2097, 3, 1));
	}
}
