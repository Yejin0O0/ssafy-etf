package com.ssafy.etf.auth;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.ssafy.etf.global.exception.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Spring Security 필터 단계의 오류를 {@code GlobalExceptionHandler}와 같은 형식으로 쓴다 (API 규약 6절, 인증 설계 05절).
 */
@Component
public class ProblemResponseWriter {

	private final JsonMapper jsonMapper;

	public ProblemResponseWriter(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode errorCode, String detail)
		throws IOException {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("type", "about:blank");
		body.put("title", errorCode.status().getReasonPhrase());
		body.put("status", errorCode.status().value());
		body.put("detail", detail);
		body.put("instance", request.getRequestURI());
		body.put("code", errorCode.name());
		body.put("errors", List.of());

		response.setStatus(errorCode.status().value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		jsonMapper.writeValue(response.getOutputStream(), body);
	}
}
