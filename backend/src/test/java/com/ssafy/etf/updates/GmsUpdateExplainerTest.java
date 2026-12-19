package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.recommendation.EtfEmbeddingProperties;
import com.sun.net.httpserver.HttpServer;

/** GMS로 소식 해설과 검사 (UPD-06, Issue #348). 실제 GMS는 부르지 않고 가짜 서버가 대신한다. 원문은 가짜 값이다. */
class GmsUpdateExplainerTest {

	private static final String API_KEY = "test-gms-key-not-real";
	private static final String INPUT = "2. 증자방식: 제3자배정증자";
	private static final UpdateExplanationRules RULES = UpdateExplanationRules.load("v1");

	private HttpServer server;
	private final List<String> bodies = new CopyOnWriteArrayList<>();
	private volatile int status = 200;
	private volatile String reply;

	@BeforeEach
	void setUp() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/chat/completions", exchange -> {
			bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		});
		server.start();
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	@Test
	@DisplayName("프롬프트와 원문 발췌를 strict JSON 스키마·temperature 0으로 보내고 응답 내용을 돌려준다")
	void sendsPromptWithStrictSchema() {
		reply = completion("{\\\"summary\\\":\\\"요약\\\"}");

		String content = explainer(true).explain(INPUT, RULES);

		assertThat(content).isEqualTo("{\"summary\":\"요약\"}");
		assertThat(bodies).singleElement().satisfies(body -> assertThat(body).contains("\"model\":\"test-model\"",
			"\"temperature\":0", "\"strict\":true", "\"evidence\"", "제3자배정증자"));
	}

	@Test
	@DisplayName("검사용 LLM 답을 읽고, 읽지 못하면 실패 판정이다")
	void readsReviewVerdict() {
		UpdateExplanation explanation = new UpdateExplanation("요약", List.of(new UpdateExplanation.Item("문장", INPUT)),
			List.of());
		reply = completion("{\\\"forbiddenExpression\\\":false,\\\"numberMismatch\\\":true}");
		assertThat(explainer(true).review(explanation, RULES))
			.isEqualTo(new UpdateExplainer.ReviewVerdict(false, true));

		reply = completion("예");
		assertThat(explainer(true).review(explanation, RULES).passed()).isFalse();
	}

	@Test
	@DisplayName("GMS 오류 응답은 호출 불가 예외이고, 메시지에 키·원문이 없다")
	void errorMessageHasNoKeyOrContent() {
		reply = "{\"error\":\"" + INPUT + "\"}";
		status = 401;

		assertThatThrownBy(() -> explainer(true).explain(INPUT, RULES))
			.isInstanceOfSatisfying(UpdateExplainerUnavailableException.class, e -> {
				assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST);
				assertThat(e.getMessage()).contains("401").doesNotContain(API_KEY).doesNotContain("제3자배정증자");
			});

		status = 400;
		assertThatThrownBy(() -> explainer(true).explain(INPUT, RULES))
			.isInstanceOf(UpdateExplainerRejectedException.class);

		status = 429;
		assertThatThrownBy(() -> explainer(true).explain(INPUT, RULES))
			.isInstanceOfSatisfying(UpdateExplainerUnavailableException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.TRANSIENT_CALL));
	}

	@Test
	@DisplayName("꺼 두면(dummy) GMS를 부르지 않고 호출 불가 예외다")
	void disabledDoesNotCall() {
		assertThatThrownBy(() -> explainer(false).explain(INPUT, RULES))
			.isInstanceOf(UpdateExplainerUnavailableException.class);
		assertThat(bodies).isEmpty();
	}

	private GmsUpdateExplainer explainer(boolean enabled) {
		String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
		return new GmsUpdateExplainer(new EtfEmbeddingProperties(baseUrl, "e", 1536, API_KEY),
			new UpdateExplainProperties(enabled, "test-model", "v1", 120), Duration.ofSeconds(5));
	}

	private static String completion(String escapedContent) {
		return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + escapedContent + "\"}}]}";
	}
}
