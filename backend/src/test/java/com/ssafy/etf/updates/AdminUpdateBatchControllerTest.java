package com.ssafy.etf.updates;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.datacollect.BatchJob;
import com.ssafy.etf.datacollect.BatchRun;
import com.ssafy.etf.datacollect.BatchStartResult;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * ETF 소식 작업 수동 실행 API의 권한과 응답 (Issue #346). 날짜(2097년)는 가짜 값이다.
 */
@ApiSliceTest(AdminUpdateBatchController.class)
class AdminUpdateBatchControllerTest {

	private static final String SYNCS = "/api/v1/admin/batch/update-company-syncs";
	private static final String RUNS = "/api/v1/admin/batch/disclosure-runs";
	private static final String EXPLAIN = "/api/v1/admin/batch/update-explanation-runs";
	/** 2097-03-11 07:00 한국 시각 */
	private static final Instant STARTED = Instant.parse("2097-03-10T22:00:00Z");

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private UpdateBatchService batchService;
	@Autowired
	private LoginTokenService loginTokenService;

	@BeforeEach
	void setUp() {
		given(loginTokenService.authenticate("admin")).willReturn(new AuthenticatedMember(1L, MemberRole.ADMIN, "f"));
		given(loginTokenService.authenticate("user")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
	}

	@Test
	@DisplayName("세 API 모두 토큰이 없으면 401 UNAUTHORIZED, USER면 403 FORBIDDEN이고 실행하지 않는다")
	void onlyAdmin() throws Exception {
		for (String path : List.of(SYNCS, RUNS, "/api/v1/admin/batch/base-rate-runs")) {
			mvc.perform(post(path)).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
			mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, "Bearer user"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		}
		then(batchService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("ADMIN이 공시 수집을 요청하면 202와 시작한 작업·시작 시각(한국 시각)을 받는다")
	void acceptsDisclosureRun() throws Exception {
		given(batchService.startDisclosureCollection()).willReturn(new BatchStartResult.Started(
			new BatchRun(BatchJob.DART_COLLECT, LocalDate.of(2097, 3, 11), STARTED)));

		mvc.perform(post(RUNS).header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.accepted").value(true))
			.andExpect(jsonPath("$.job").value("DART_COLLECT"))
			.andExpect(jsonPath("$.startedAt").value("2097-03-11T07:00:00+09:00"));
	}

	@Test
	@DisplayName("ADMIN이 기준금리 수집을 요청하면 202와 BOK_RATE를 받는다")
	void acceptsBaseRateRun() throws Exception {
		given(batchService.startBaseRateCollection()).willReturn(new BatchStartResult.Started(
			new BatchRun(BatchJob.BOK_RATE, LocalDate.of(2097, 3, 11), STARTED)));

		mvc.perform(post("/api/v1/admin/batch/base-rate-runs").header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.accepted").value(true))
			.andExpect(jsonPath("$.job").value("BOK_RATE"));
	}

	@Test
	@DisplayName("다른 소식 작업이 돌고 있으면 200에 accepted=false와 지금 돌고 있는 작업을 받는다")
	void returnsRunningJob() throws Exception {
		given(batchService.startCompanySync()).willReturn(new BatchStartResult.AlreadyRunning(
			new BatchRun(BatchJob.DART_COLLECT, LocalDate.of(2097, 3, 11), STARTED)));

		mvc.perform(post(SYNCS).header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accepted").value(false))
			.andExpect(jsonPath("$.job").value("DART_COLLECT"));
	}

	@Test
	@DisplayName("ADMIN이 소식 해설 다시 만들기를 요청하면 그 대상으로 시작하고, 허용값 밖 대상은 400 MALFORMED_REQUEST다")
	void acceptsExplanationRun() throws Exception {
		given(batchService.startExplanation(UpdateRegeneration.FALLBACK)).willReturn(new BatchStartResult.Started(
			new BatchRun(BatchJob.UPDATE_EXPLAIN, LocalDate.of(2097, 3, 11), STARTED)));

		mvc.perform(post(EXPLAIN).param("regeneration", "FALLBACK").header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.job").value("UPDATE_EXPLAIN"));
		mvc.perform(post(EXPLAIN).param("regeneration", "ALL").header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		mvc.perform(post(EXPLAIN).header(HttpHeaders.AUTHORIZATION, "Bearer user")).andExpect(status().isForbidden());
	}
}
