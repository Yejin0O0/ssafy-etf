package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.ssafy.etf.datacollect.EtfroCallException.Kind;

/**
 * 상장폐지일 수집 한 번 (Issue #258, data-pipeline.md 신규 상장·상장폐지). ETFro와 Mapper는 가짜로 대신한다. 종목코드·응답·날짜는 가짜 값이다.
 */
class DelistedDateCollectionServiceTest {

	private static final LocalDate TARGET = LocalDate.of(2097, 3, 6);
	private static final LocalDate DELISTED_ON = LocalDate.of(2097, 3, 2);
	private static final Instant NOW = Instant.parse("2097-03-06T23:30:00Z");
	private static final LocalDateTime NOW_UTC = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);
	private static final Duration INTERVAL = Duration.ofMillis(200);

	private final EtfroClient client = mock(EtfroClient.class);
	private final DelistedDateMapper mapper = mock(DelistedDateMapper.class);
	private final List<Duration> sleeps = new ArrayList<>();

	private DelistedDateCollectionService service;

	@BeforeEach
	void setUp() {
		service = new DelistedDateCollectionService(client, mapper, new EtfroProperties("https://example.invalid",
			INTERVAL), sleeps::add, Clock.fixed(NOW, ZoneOffset.UTC));
		given(mapper.recordDelistedOn(anyString(), any(), any())).willReturn(1);
	}

	@Test
	@DisplayName("상장폐지 종목의 JSON에 delisted.date가 있으면 폐지일을 기록한다")
	void recordsDelistedDateWhenPresent() {
		targets("900001");
		given(client.fetch("900001")).willReturn(delisted("900001", "20970302"));

		service.collect(TARGET);

		verify(mapper).recordDelistedOn("900001", DELISTED_ON, NOW_UTC);
	}

	@Test
	@DisplayName("감지일이 목표 거래일에서 재시도 기한(180일) 안인 종목만 고른다")
	void looksUpWithinRetryWindow() {
		targets();

		service.collect(TARGET);

		verify(mapper).findTickersToLookUp(TARGET.minusDays(180));
		verifyNoInteractions(client);
		assertThat(sleeps).isEmpty();
	}

	@Test
	@DisplayName("JSON이 404면 폐지일을 비워 두고 다음 종목으로 넘어간다")
	void notFoundLeavesEmpty() {
		targets("900001", "900002");
		given(client.fetch("900001")).willThrow(new EtfroCallException(Kind.NOT_FOUND, "ETFro 응답 상태 404", null));
		given(client.fetch("900002")).willReturn(delisted("900002", "20970302"));

		service.collect(TARGET);

		verify(client, times(1)).fetch("900001");
		verify(mapper, never()).recordDelistedOn(eq("900001"), any(), any());
		verify(mapper).recordDelistedOn("900002", DELISTED_ON, NOW_UTC);
	}

	@Test
	@DisplayName("JSON에 delisted가 없으면 폐지일을 비워 둔다")
	void missingDelistedKeyLeavesEmpty() {
		targets("900001");
		given(client.fetch("900001")).willReturn("{\"code\":\"900001\"}");

		service.collect(TARGET);

		verify(mapper, never()).recordDelistedOn(any(), any(), any());
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, names = {"TRANSIENT", "RATE_LIMITED"})
	@DisplayName("네트워크 오류·5xx·429는 3회까지 다시 부르고, 그래도 실패하면 그 종목만 건너뛴다")
	void transientFailureSkipsOnlyThatTickerAfterRetries(Kind kind) {
		targets("900001", "900002");
		given(client.fetch("900001")).willThrow(new EtfroCallException(kind, "ETFro 응답 상태 503", null));
		given(client.fetch("900002")).willReturn(delisted("900002", "20970302"));

		assertThatCode(() -> service.collect(TARGET)).doesNotThrowAnyException();

		verify(client, times(1 + EtfroCollectionService.MAX_RETRIES)).fetch("900001");
		verify(mapper, never()).recordDelistedOn(eq("900001"), any(), any());
		verify(mapper).recordDelistedOn("900002", DELISTED_ON, NOW_UTC);
		assertThat(sleeps).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4),
			INTERVAL, INTERVAL);
	}

	@Test
	@DisplayName("일시적 실패가 재시도 중에 풀리면 폐지일을 기록한다")
	void transientFailureRecoversOnRetry() {
		targets("900001");
		given(client.fetch("900001")).willThrow(new EtfroCallException(Kind.TRANSIENT, "ETFro 호출 실패", null))
			.willReturn(delisted("900001", "20970302"));

		service.collect(TARGET);

		verify(mapper).recordDelistedOn("900001", DELISTED_ON, NOW_UTC);
	}

	@Test
	@DisplayName("인증·요청 오류면 남은 종목을 부르지 않고 예외 없이 끝낸다")
	void authRequestStopsRemainingCallsWithoutThrowing() {
		targets("900001", "900002");
		given(client.fetch("900001")).willThrow(new EtfroCallException(Kind.AUTH_REQUEST, "ETFro 응답 상태 403", null));

		assertThatCode(() -> service.collect(TARGET)).doesNotThrowAnyException();

		verify(client, times(1)).fetch("900001");
		verify(client, never()).fetch("900002");
		verify(mapper, never()).recordDelistedOn(any(), any(), any());
	}

	@Test
	@DisplayName("응답 종목코드가 요청과 다르거나 JSON을 읽을 수 없으면 그 종목을 건너뛴다")
	void codeMismatchOrInvalidJsonSkipsTicker() {
		targets("900001", "900002", "900003");
		given(client.fetch("900001")).willReturn(delisted("900009", "20970302"));
		given(client.fetch("900002")).willReturn("{not json");
		given(client.fetch("900003")).willReturn(delisted("900003", "20970302"));

		service.collect(TARGET);

		verify(mapper, never()).recordDelistedOn(eq("900001"), any(), any());
		verify(mapper, never()).recordDelistedOn(eq("900002"), any(), any());
		verify(mapper).recordDelistedOn("900003", DELISTED_ON, NOW_UTC);
	}

	@Test
	@DisplayName("종목 사이와 마지막 호출 뒤에 설정한 호출 간격만큼 기다린다(다음 ETFro 수집의 첫 호출과의 간격)")
	void callsWithConfiguredInterval() {
		targets("900001", "900002", "900003");
		given(client.fetch(anyString())).willThrow(new EtfroCallException(Kind.NOT_FOUND, "ETFro 응답 상태 404", null));

		service.collect(TARGET);

		assertThat(sleeps).containsExactly(INTERVAL, INTERVAL, INTERVAL);
	}

	@Test
	@DisplayName("폐지일이 목표 거래일보다 늦으면 지금 폐지 건과 맞지 않아 기록하지 않고 다음 배치에서 다시 찾는다")
	void delistedDateAfterTargetIsNotRecorded() {
		targets("900001", "900002");
		given(client.fetch("900001")).willReturn(delisted("900001", "20970307"));
		given(client.fetch("900002")).willReturn(delisted("900002", "20970306"));

		service.collect(TARGET);

		verify(mapper, never()).recordDelistedOn(eq("900001"), any(), any());
		verify(mapper).recordDelistedOn("900002", TARGET, NOW_UTC);
	}

	private void targets(String... tickers) {
		given(mapper.findTickersToLookUp(any())).willReturn(List.of(tickers));
	}

	private static String delisted(String code, String date) {
		return "{\"code\":\"" + code + "\",\"delisted\":{\"date\":" + date + "}}";
	}
}
