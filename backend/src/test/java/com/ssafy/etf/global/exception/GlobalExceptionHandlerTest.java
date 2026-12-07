package com.ssafy.etf.global.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 오류 응답 형식 (API 규약 6·7절).
 */
@WebMvcTest(GlobalExceptionHandlerTest.TestController.class)
@Import(GlobalExceptionHandlerTest.TestController.class)
class GlobalExceptionHandlerTest {

	private static final String PROBLEM_JSON = "application/problem+json";

	@Autowired
	private MockMvc mockMvc;

	@Test
	@DisplayName("입력값 검증에 실패하면 400 INVALID_INPUT과 필드별 오류를 주고, 입력값은 담지 않는다")
	void returnsFieldErrorsWhenValidationFails() throws Exception {
		String body = """
			{"email": "not-email", "nickname": "a", "password": ""}
			""";

		ResultActions result = mockMvc.perform(post("/test/signup")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));

		expectProblem(result, 400, "INVALID_INPUT")
			.andExpect(jsonPath("$.instance").value("/test/signup"))
			.andExpect(jsonPath("$.errors.length()").value(3))
			.andExpect(jsonPath("$.errors[?(@.field == 'email')].code").value("INVALID_FORMAT"))
			.andExpect(jsonPath("$.errors[?(@.field == 'nickname')].code").value("TOO_SHORT"))
			.andExpect(jsonPath("$.errors[?(@.field == 'password')].code").value("REQUIRED"))
			.andExpect(content().string(org.hamcrest.Matchers.not(
				org.hamcrest.Matchers.containsString("not-email"))));
	}

	@Test
	@DisplayName("쿼리 파라미터가 범위를 벗어나면 400 INVALID_INPUT과 OUT_OF_RANGE를 준다")
	void returnsInvalidInputWhenParamOutOfRange() throws Exception {
		expectProblem(mockMvc.perform(get("/test/items").param("size", "101")), 400, "INVALID_INPUT")
			.andExpect(jsonPath("$.errors[0].field").value("size"))
			.andExpect(jsonPath("$.errors[0].code").value("OUT_OF_RANGE"));
	}

	@Test
	@DisplayName("JSON 형식이 틀리면 400 MALFORMED_REQUEST를 준다")
	void returnsMalformedRequestWhenJsonBroken() throws Exception {
		ResultActions result = mockMvc.perform(post("/test/signup")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{not json"));

		expectProblem(result, 400, "MALFORMED_REQUEST");
	}

	@Test
	@DisplayName("파라미터 타입이 틀리면 400 MALFORMED_REQUEST를 준다")
	void returnsMalformedRequestWhenParamTypeMismatch() throws Exception {
		expectProblem(mockMvc.perform(get("/test/items").param("size", "abc")), 400, "MALFORMED_REQUEST");
	}

	@Test
	@DisplayName("없는 주소는 404 RESOURCE_NOT_FOUND를 준다")
	void returnsResourceNotFoundForUnknownUrl() throws Exception {
		expectProblem(mockMvc.perform(get("/test/nothing-here")), 404, "RESOURCE_NOT_FOUND");
	}

	@Test
	@DisplayName("지원하지 않는 메서드는 405 METHOD_NOT_ALLOWED를 준다")
	void returnsMethodNotAllowedForUnsupportedMethod() throws Exception {
		expectProblem(mockMvc.perform(post("/test/items")), 405, "METHOD_NOT_ALLOWED");
	}

	@Test
	@DisplayName("업무 예외는 그 오류 코드와 상태를 준다")
	void returnsErrorCodeOfBusinessException() throws Exception {
		expectProblem(mockMvc.perform(get("/test/business")), 409, "TEST_CONFLICT");
	}

	@Test
	@DisplayName("예상하지 못한 오류는 내부 정보 없이 500 INTERNAL_ERROR를 준다")
	void hidesInternalDetailOnUnexpectedError() throws Exception {
		expectProblem(mockMvc.perform(get("/test/unexpected")), 500, "INTERNAL_ERROR")
			.andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.INTERNAL_ERROR_DETAIL))
			.andExpect(content().string(org.hamcrest.Matchers.not(
				org.hamcrest.Matchers.containsString("secret"))));
	}

	private static ResultActions expectProblem(ResultActions result, int status, String code) throws Exception {
		return result
			.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
			.andExpect(jsonPath("$.type").value("about:blank"))
			.andExpect(jsonPath("$.status").value(status))
			.andExpect(jsonPath("$.code").value(code))
			.andExpect(jsonPath("$.errors").isArray());
	}

	enum TestErrorCode implements ErrorCode {
		TEST_CONFLICT;

		@Override
		public HttpStatus status() {
			return HttpStatus.CONFLICT;
		}
	}

	record SignupRequest(@Email String email, @Size(min = 2, max = 10) String nickname, @NotBlank String password) {
	}

	@RestController
	static class TestController {

		@PostMapping("/test/signup")
		void signup(
			@Valid
			@RequestBody
			SignupRequest request) {
			// 요청 검증만 확인한다
		}

		@GetMapping("/test/items")
		void items(
			@RequestParam
			@Max(100)
			int size) {
			// 요청 검증만 확인한다
		}

		@GetMapping("/test/business")
		void business() {
			throw new BusinessException(TestErrorCode.TEST_CONFLICT, "충돌");
		}

		@GetMapping("/test/unexpected")
		void unexpected() {
			throw new IllegalStateException("secret internal message");
		}
	}
}
