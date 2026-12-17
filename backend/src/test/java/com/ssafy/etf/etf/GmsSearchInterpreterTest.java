package com.ssafy.etf.etf;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ssafy.etf.recommendation.EtfEmbeddingProperties;
import com.sun.net.httpserver.HttpServer;

/** GMS LLM으로 검색어 해석 (MVP-L10, ADR 0036). 실제 GMS는 부르지 않고 가짜 서버가 대신한다. */
class GmsSearchInterpreterTest {

	private static final String API_KEY = "test-gms-key-not-real";
	private static final String QUERY = "배당 많이 주는 반도체";

	private HttpServer server;
	private final List<String> bodies = new CopyOnWriteArrayList<>();
	private final List<String> authorizations = new CopyOnWriteArrayList<>();
	private volatile int status = 200;
	private volatile String reply;
	private volatile long delayMillis;

	@BeforeEach
	void setUp() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/chat/completions", exchange -> {
			bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
			try {
				Thread.sleep(delayMillis);
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
			}
			byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		});
		server.start();
		reply = completion("{\\\"searchIntent\\\":\\\"ETF_SEARCH\\\",\\\"assetClass\\\":null,"
			+ "\\\"region\\\":\\\"JAPAN\\\",\\\"theme\\\":\\\"반도체\\\",\\\"riskLevel\\\":null,"
			+ "\\\"yieldMultiple\\\":null,\\\"currencyHedged\\\":null,\\\"issuer\\\":null,"
			+ "\\\"lowTotalFee\\\":false,\\\"highDistributionRate\\\":true,"
			+ "\\\"remainingText\\\":\\\"\\\"}");
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	@Test
	@DisplayName("원문과 운용사 허용값을 JSON 스키마·temperature 0으로 보내고, 응답을 해석 조건으로 바꾼다. 허용값 밖 값은 버린다")
	void sendsSchemaAndParsesReply() {
		SearchInterpretation result = interpreter(Duration.ofSeconds(5)).interpret(QUERY, List.of("삼성자산운용"));

		assertThat(result.conditions()).containsExactly(new SearchCondition(SearchConditionKey.THEME, "반도체"),
			new SearchCondition(SearchConditionKey.DISTRIBUTION_RATE, null));
		assertThat(authorizations).containsExactly("Bearer " + API_KEY);
		assertThat(bodies).singleElement().satisfies(body -> assertThat(body).contains("\"model\":\"gpt-4.1-mini\"",
			"\"temperature\":0", "\"json_schema\"", "\"strict\":true", QUERY, "삼성자산운용"));
	}

	@Test
	@DisplayName("API가 오류로 답하면 실패 예외를 던지고, 메시지에 API 키와 검색어가 없다")
	void apiErrorFails() {
		status = 500;
		reply = "{\"error\":\"" + QUERY + "\"}";

		assertThatThrownBy(() -> interpreter(Duration.ofSeconds(5)).interpret(QUERY, List.of()))
			.isInstanceOf(SearchInterpretationFailedException.class)
			.hasMessageContaining("status=500")
			.message().doesNotContain(API_KEY).doesNotContain("배당");
	}

	@Test
	@DisplayName("시간 안에 응답하지 않으면 실패 예외를 던진다")
	void timeoutFails() {
		delayMillis = 1_000;

		assertThatThrownBy(() -> interpreter(Duration.ofMillis(200)).interpret(QUERY, List.of()))
			.isInstanceOf(SearchInterpretationFailedException.class);
	}

	@Test
	@DisplayName("응답 내용이 JSON이 아니거나 비어 있으면 실패 예외를 던진다")
	void unreadableReplyFails() {
		reply = completion("반도체 ETF를 찾으시는군요");
		assertThatThrownBy(() -> interpreter(Duration.ofSeconds(5)).interpret(QUERY, List.of()))
			.isInstanceOf(SearchInterpretationFailedException.class);

		reply = "{\"choices\":[]}";
		assertThatThrownBy(() -> interpreter(Duration.ofSeconds(5)).interpret(QUERY, List.of()))
			.isInstanceOf(SearchInterpretationFailedException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"choices\":[null]}", "{\"choices\":[{\"message\":{\"content\":\"null\"}}]}",
		"{\"choices\":[{\"message\":{\"content\":\"[1]\"}}]}"})
	@DisplayName("choices 항목이나 해석 JSON이 null·객체 아님이면 500이 아니라 실패 예외를 던진다")
	void nullReplyFails(String body) {
		reply = body;
		assertThatThrownBy(() -> interpreter(Duration.ofSeconds(5)).interpret(QUERY, List.of()))
			.isInstanceOf(SearchInterpretationFailedException.class);
	}

	@Test
	@DisplayName("API 키나 주소가 없으면 부르지 않고 실패 예외를 던진다")
	void missingConfigurationFails() {
		GmsSearchInterpreter noKey = new GmsSearchInterpreter(new EtfEmbeddingProperties(url(), "m", 3, ""),
			new EtfSearchProperties("gpt-4.1-mini", 0.3), Duration.ofSeconds(5));
		GmsSearchInterpreter noUrl = new GmsSearchInterpreter(new EtfEmbeddingProperties("", "m", 3, API_KEY),
			new EtfSearchProperties("gpt-4.1-mini", 0.3), Duration.ofSeconds(5));

		assertThatThrownBy(() -> noKey.interpret(QUERY, List.of()))
			.isInstanceOf(SearchInterpretationFailedException.class);
		assertThatThrownBy(() -> noUrl.interpret(QUERY, List.of()))
			.isInstanceOf(SearchInterpretationFailedException.class);
		assertThat(bodies).isEmpty();
	}

	private GmsSearchInterpreter interpreter(Duration readTimeout) {
		return new GmsSearchInterpreter(new EtfEmbeddingProperties(url(), "text-embedding-3-small", 3, API_KEY),
			new EtfSearchProperties("gpt-4.1-mini", 0.3), readTimeout);
	}

	private String url() {
		return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
	}

	private static String completion(String escapedContent) {
		return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + escapedContent + "\"}}]}";
	}
}
