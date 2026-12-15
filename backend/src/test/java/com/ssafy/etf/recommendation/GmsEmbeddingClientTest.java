package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** GMS 임베딩 API 호출 (ADR 0024). 실제 GMS는 부르지 않고 가짜 서버가 대신한다. */
class GmsEmbeddingClientTest {
	private static final String API_KEY = "test-gms-key-not-real";
	private static final FakeGmsServer GMS = new FakeGmsServer();

	@BeforeEach
	void setUp() {
		GMS.reset();
	}

	@AfterAll
	static void tearDown() {
		GMS.stop();
	}

	private static GmsEmbeddingClient client(String apiKey, String baseUrl) {
		// 가짜 서버는 3차원 벡터를 돌려준다
		return new GmsEmbeddingClient(new EtfEmbeddingProperties(baseUrl, "text-embedding-3-small", 3, apiKey));
	}

	@Test
	@DisplayName("모델과 입력 텍스트를 API 키와 함께 보내고, 응답의 벡터를 돌려준다")
	void sendsModelAndTextWithApiKeyAndReturnsVector() {
		float[] vector = client(API_KEY, GMS.url()).embed("더미 지수\n더미전자");

		assertThat(vector).containsExactly(0.25f, -0.5f, 1.0f);
		assertThat(GMS.requests()).singleElement().satisfies(request -> {
			assertThat(request.path()).isEqualTo("/v1/embeddings");
			assertThat(request.authorization()).isEqualTo("Bearer " + API_KEY);
			assertThat(request.body()).contains("\"model\":\"text-embedding-3-small\"",
				"\"input\":\"더미 지수\\n더미전자\"");
		});
	}

	@Test
	@DisplayName("API가 401·403으로 답하거나 키가 없으면 인증·요청 오류(③) 예외를 던진다")
	void throwsAuthFailureOnUnauthorized() {
		GMS.fail(401);
		assertThatThrownBy(() -> client(API_KEY, GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingAuthException.class)
			.hasMessageContaining("status=401");

		GMS.fail(403);
		assertThatThrownBy(() -> client(API_KEY, GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingAuthException.class);

		assertThatThrownBy(() -> client("", GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingAuthException.class);
	}

	@Test
	@DisplayName("모델 이름은 설정값을 쓴다")
	void usesConfiguredModel() {
		assertThat(client(API_KEY, GMS.url()).model()).isEqualTo("text-embedding-3-small");
	}

	@Test
	@DisplayName("API가 오류로 답하면 상태 코드를 담은 예외를 던지고, 메시지에 API 키가 없다")
	void throwsWithoutSecretWhenApiFails() {
		GMS.fail();

		assertThatThrownBy(() -> client(API_KEY, GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("status=500")
			.message().doesNotContain(API_KEY);
	}

	@Test
	@DisplayName("응답의 첫 항목이 null이면 예외를 던진다")
	void throwsWhenFirstItemIsNull() {
		GMS.respondWith("{\"object\":\"list\",\"data\":[null]}");

		assertThatThrownBy(() -> client(API_KEY, GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("벡터가 없다");
	}

	@Test
	@DisplayName("응답에 벡터가 없으면 예외를 던진다")
	void throwsWhenVectorMissing() {
		GMS.respondWith("{\"object\":\"list\",\"data\":[{}]}");

		assertThatThrownBy(() -> client(API_KEY, GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("벡터가 없다");
	}

	@Test
	@DisplayName("HTTPS가 아닌 외부 주소에는 API 키를 보내지 않고 예외를 던진다. 같은 PC(localhost) 주소만 HTTP를 허용한다")
	void refusesPlainHttpToRemoteHost() {
		assertThatThrownBy(() -> client(API_KEY, "http://embedding.example.com/v1").embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("HTTPS")
			.message().doesNotContain("embedding.example.com");
		assertThatThrownBy(() -> client(API_KEY, "ftp://localhost/v1").embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("HTTPS");
		assertThatThrownBy(() -> client(API_KEY, "not a url").embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class);
	}

	@Test
	@DisplayName("응답 벡터의 차원이 설정과 다르면 예외를 던진다. 잘못된 벡터로 기존 임베딩을 덮어쓰지 않게 한다")
	void throwsWhenDimensionDiffers() {
		GMS.respondWith("{\"object\":\"list\",\"data\":[{\"embedding\":[0.25,-0.5]}]}");

		assertThatThrownBy(() -> client(API_KEY, GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("expected=3", "actual=2");
	}

	@Test
	@DisplayName("모든 성분이 0인 벡터는 코사인 유사도에 쓸 수 없으므로 예외를 던진다")
	void throwsWhenVectorIsAllZero() {
		GMS.respondWith("{\"object\":\"list\",\"data\":[{\"embedding\":[0.0,0.0,0.0]}]}");

		assertThatThrownBy(() -> client(API_KEY, GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("쓸 수 없는 벡터");
	}

	@Test
	@DisplayName("API에 연결하지 못하면 예외를 던진다")
	void throwsWhenUnreachable() {
		assertThatThrownBy(() -> client(API_KEY, "http://127.0.0.1:1/v1").embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class);
	}

	@Test
	@DisplayName("API 키가 없으면 요청하지 않고 예외를 던진다")
	void throwsWithoutRequestWhenApiKeyMissing() {
		assertThatThrownBy(() -> client(" ", GMS.url()).embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("GMS_API_KEY");
		assertThat(GMS.requests()).isEmpty();
	}

	@Test
	@DisplayName("API 주소가 없으면 요청하지 않고 예외를 던진다")
	void throwsWithoutRequestWhenBaseUrlMissing() {
		assertThatThrownBy(() -> client(API_KEY, " ").embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("GMS_BASE_URL");
		assertThatThrownBy(() -> client(API_KEY, null).embed("더미전자"))
			.isInstanceOf(EmbeddingFailedException.class)
			.hasMessageContaining("GMS_BASE_URL");
		assertThat(GMS.requests()).isEmpty();
	}

	@Test
	@DisplayName("설정 문자열에 API 키와 API 주소가 나오지 않는다")
	void propertiesToStringHidesApiKeyAndBaseUrl() {
		assertThat(new EtfEmbeddingProperties(GMS.url(), "m", 3, API_KEY).toString()).doesNotContain(API_KEY,
			GMS.url());
	}

	@Test
	@DisplayName("연결에 실패해도 예외 메시지에 API 주소가 없다")
	void failureMessageHidesBaseUrl() {
		assertThatThrownBy(() -> client(API_KEY, "http://127.0.0.1:1/v1").embed("더미전자"))
			.message().doesNotContain("127.0.0.1");
	}

	/** GMS(OpenAI 호환) 임베딩 API를 대신하는 테스트용 서버 */
	private static final class FakeGmsServer {
		private final HttpServer server;
		private final List<Request> requests = new ArrayList<>();
		private int status = 200;
		private String body;

		record Request(String path, String authorization, String body) {
		}

		FakeGmsServer() {
			try {
				server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			} catch (IOException ex) {
				throw new UncheckedIOException(ex);
			}
			server.createContext("/v1/embeddings", exchange -> {
				requests.add(new Request(exchange.getRequestURI().getPath(),
					exchange.getRequestHeaders().getFirst("Authorization"),
					new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
				respond(exchange, status, body != null ? body : status == 200
					? "{\"object\":\"list\",\"data\":[{\"object\":\"embedding\",\"index\":0,"
						+ "\"embedding\":[0.25,-0.5,1.0]}],\"model\":\"text-embedding-3-small\"}"
					: "{\"error\":{\"message\":\"fail\"}}");
			});
			server.start();
		}

		String url() {
			return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
		}

		List<Request> requests() {
			return requests;
		}

		void respondWith(String json) {
			body = json;
		}

		void fail() {
			fail(500);
		}

		void fail(int code) {
			status = code;
		}

		void reset() {
			requests.clear();
			body = null;
			status = 200;
		}

		void stop() {
			server.stop(0);
		}

		private static void respond(HttpExchange exchange, int status, String json) throws IOException {
			byte[] body = json.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		}
	}
}
