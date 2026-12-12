package com.ssafy.etf.auth;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * 카카오의 토큰·회원 확인·연결 끊기 API를 대신하는 테스트용 서버. 실제 카카오는 부르지 않는다.
 */
final class FakeKakaoServer {

	private final HttpServer server;
	private final List<String> tokenRequests = new ArrayList<>();
	private int tokenStatus = 200;
	private int userStatus = 200;
	private final List<UnlinkRequest> unlinkRequests = new ArrayList<>();
	private int unlinkStatus = 200;

	/** 연결 끊기 API가 받은 요청 */
	record UnlinkRequest(String authorization, String contentType, String body) {
	}

	FakeKakaoServer() {
		try {
			server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		} catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		server.createContext("/oauth/token", exchange -> {
			tokenRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			respond(exchange, tokenStatus, tokenStatus == 200
				? "{\"access_token\":\"fake-kakao-access\",\"token_type\":\"bearer\",\"expires_in\":100}"
				: "{\"error\":\"invalid_grant\"}");
		});
		server.createContext("/v2/user/me", exchange -> respond(exchange, userStatus,
			userStatus == 200 ? "{\"id\":7400001}" : "{\"msg\":\"fail\",\"code\":-1}"));
		server.createContext("/v1/user/unlink", exchange -> {
			unlinkRequests.add(new UnlinkRequest(exchange.getRequestHeaders().getFirst("Authorization"),
				exchange.getRequestHeaders().getFirst("Content-Type"),
				new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
			respond(exchange, unlinkStatus,
				unlinkStatus == 200 ? "{\"id\":7400001}" : "{\"msg\":\"fail\",\"code\":-1}");
		});
		server.start();
	}

	String url(String path) {
		return "http://127.0.0.1:" + server.getAddress().getPort() + path;
	}

	/** 토큰 API가 받은 요청 본문들 */
	List<String> tokenRequests() {
		return tokenRequests;
	}

	void failToken() {
		tokenStatus = 400;
	}

	void failUserInfo() {
		userStatus = 500;
	}

	List<UnlinkRequest> unlinkRequests() {
		return unlinkRequests;
	}

	void failUnlink() {
		unlinkStatus = 500;
	}

	void reset() {
		tokenRequests.clear();
		unlinkRequests.clear();
		unlinkStatus = 200;
		tokenStatus = 200;
		userStatus = 200;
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
