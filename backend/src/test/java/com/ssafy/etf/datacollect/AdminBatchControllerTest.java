package com.ssafy.etf.datacollect;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 배치 수동 갱신 API의 권한·접수 응답·상태 응답 모양 (Issue #240, data-pipeline.md 실행 방식과 일상 수집). 날짜(2097년)는 가짜 값이다.
 */
@ApiSliceTest(AdminBatchController.class)
class AdminBatchControllerTest {

	private static final String DAILY_RUNS = "/api/v1/admin/batch/daily-runs";
	private static final String INITIAL_LOADS = "/api/v1/admin/batch/initial-loads";
	private static final String STATUS = "/api/v1/admin/batch/status";

	private static final LocalDate TARGET = LocalDate.of(2097, 3, 11);
	private static final OffsetDateTime STARTED = OffsetDateTime.of(2097, 3, 12, 8, 30, 0, 0, ZoneOffset.ofHours(9));

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private BatchRunRequestService requestService;
	@MockitoBean
	private BatchStatusService statusService;
	@Autowired
	private LoginTokenService loginTokenService;

	@BeforeEach
	void setUp() {
		given(loginTokenService.authenticate("admin")).willReturn(new AuthenticatedMember(1L, MemberRole.ADMIN, "f"));
		given(loginTokenService.authenticate("user")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
	}

	@Test
	@DisplayName("세 API 모두 토큰이 없으면 401 UNAUTHORIZED, USER면 403 FORBIDDEN이고 실행·조회를 하지 않는다")
	void onlyAdmin() throws Exception {
		for (MockHttpServletRequestBuilder request : List.of(post(DAILY_RUNS), post(INITIAL_LOADS), get(STATUS))) {
			mvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		}
		for (MockHttpServletRequestBuilder request : List.of(post(DAILY_RUNS), post(INITIAL_LOADS), get(STATUS))) {
			mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer user"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		}
		then(requestService).shouldHaveNoInteractions();
		then(statusService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("ADMIN이 일상 수집을 요청하면 202와 시작한 실행(종류·목표 거래일·시작 시각)을 받는다")
	void acceptsDailyRun() throws Exception {
		given(requestService.requestDailyCollection()).willReturn(new BatchRunRequestResponse(true,
			new BatchRunResponse(BatchRunType.DAILY_COLLECTION, TARGET, STARTED)));

		mvc.perform(post(DAILY_RUNS).header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.accepted").value(true))
			.andExpect(jsonPath("$.run.type").value("DAILY_COLLECTION"))
			.andExpect(jsonPath("$.run.baseDate").value("2097-03-11"))
			.andExpect(jsonPath("$.run.startedAt").value("2097-03-12T08:30:00+09:00"));
	}

	@Test
	@DisplayName("ADMIN이 초기 적재를 요청하면 202와 적재 시작일을 받는다")
	void acceptsInitialLoad() throws Exception {
		LocalDate start = InitialLoadService.startDate(TARGET);
		given(requestService.requestInitialLoad()).willReturn(
			new BatchRunRequestResponse(true, new BatchRunResponse(BatchRunType.INITIAL_LOAD, start, STARTED)));

		mvc.perform(post(INITIAL_LOADS).header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.accepted").value(true))
			.andExpect(jsonPath("$.run.type").value("INITIAL_LOAD"))
			.andExpect(jsonPath("$.run.baseDate").value(start.toString()));
	}

	@Test
	@DisplayName("실행 중에 다시 요청하면 200과 accepted=false, 지금 돌고 있는 실행 정보를 받는다")
	void returnsRunning() throws Exception {
		BatchRunRequestResponse running = new BatchRunRequestResponse(false,
			new BatchRunResponse(BatchRunType.DAILY_COLLECTION, TARGET, STARTED));
		given(requestService.requestDailyCollection()).willReturn(running);
		given(requestService.requestInitialLoad()).willReturn(running);

		for (String path : List.of(DAILY_RUNS, INITIAL_LOADS)) {
			mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accepted").value(false))
				.andExpect(jsonPath("$.run.type").value("DAILY_COLLECTION"))
				.andExpect(jsonPath("$.run.baseDate").value("2097-03-11"));
		}
	}

	@Test
	@DisplayName("상태 조회는 작업별 상태·목표 거래일과 공개·임베딩 상태를 따로 주고, 기록 없는 공개는 WAITING이다")
	void returnsStatus() throws Exception {
		BatchJobStatusResponse krx = new BatchJobStatusResponse(BatchJob.KRX_DAILY, TARGET, BatchJobState.SUCCESS, null,
			null, 100, 100, 0, 0, STARTED, STARTED.plusMinutes(1));
		BatchJobStatusResponse etfro = new BatchJobStatusResponse(BatchJob.ETFRO_DAILY, TARGET, BatchJobState.FAILED,
			BatchErrorType.AUTH_REQUEST, "ETFro 응답 상태 401", null, null, null, 0, STARTED, STARTED.plusMinutes(2));
		BatchJobStatusResponse risk = waiting(BatchJob.RISK_CALC, TARGET);
		given(statusService.status()).willReturn(new BatchStatusResponse(TARGET, TARGET, TARGET.minusDays(3), true,
			null, List.of(krx, etfro, risk), waiting(BatchJob.DAILY_PUBLISH, TARGET),
			waiting(BatchJob.EMBEDDING, TARGET),
			waiting(BatchJob.INITIAL_LOAD, InitialLoadService.startDate(TARGET))));

		mvc.perform(get(STATUS).header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.targetBaseDate").value("2097-03-11"))
			.andExpect(jsonPath("$.publishedBaseDate").value("2097-03-08"))
			.andExpect(jsonPath("$.delayed").value(true))
			.andExpect(jsonPath("$.running").isEmpty())
			.andExpect(jsonPath("$.jobs[0].job").value("KRX_DAILY"))
			.andExpect(jsonPath("$.jobs[0].status").value("SUCCESS"))
			.andExpect(jsonPath("$.jobs[1].job").value("ETFRO_DAILY"))
			.andExpect(jsonPath("$.jobs[1].baseDate").value("2097-03-11"))
			.andExpect(jsonPath("$.jobs[1].status").value("FAILED"))
			.andExpect(jsonPath("$.jobs[1].errorType").value("AUTH_REQUEST"))
			.andExpect(jsonPath("$.jobs[2].status").value("WAITING"))
			.andExpect(jsonPath("$.publish.job").value("DAILY_PUBLISH"))
			.andExpect(jsonPath("$.publish.status").value("WAITING"))
			.andExpect(jsonPath("$.embedding.job").value("EMBEDDING"))
			.andExpect(jsonPath("$.initialLoad.job").value("INITIAL_LOAD"));
	}

	private static BatchJobStatusResponse waiting(BatchJob job, LocalDate baseDate) {
		return new BatchJobStatusResponse(job, baseDate, BatchJobState.WAITING, null, null, null, null, null, null,
			null, null);
	}
}
