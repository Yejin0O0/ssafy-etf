package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 카카오 연결 끊기 요청 (MVP-A06, 인증 설계 04). 카카오는 가짜 서버가 대신한다. */
@ExtendWith(OutputCaptureExtension.class)
class KakaoUnlinkClientTest {
	private static final String ADMIN_KEY = "test-admin-key-not-real";
	private static final FakeKakaoServer KAKAO = new FakeKakaoServer();

	@BeforeEach
	void setUp() {
		KAKAO.reset();
	}

	private static KakaoUnlinkClient client(String adminKey, String unlinkUri) {
		return new KakaoUnlinkClient(new KakaoProperties("rest-key", "", "http://localhost/cb",
			"http://localhost/authorize", "http://localhost/token", "http://localhost/me", adminKey, unlinkUri));
	}

	@Test
	@DisplayName("어드민 키와 카카오 회원번호로 연결 끊기를 요청한다")
	void requestsUnlinkWithAdminKeyAndKakaoUserId() {
		boolean unlinked = client(ADMIN_KEY, KAKAO.url("/v1/user/unlink")).unlink(74L, "7400001");

		assertThat(unlinked).isTrue();
		assertThat(KAKAO.unlinkRequests()).singleElement().satisfies(request -> {
			assertThat(request.authorization()).isEqualTo("KakaoAK " + ADMIN_KEY);
			assertThat(request.contentType()).startsWith("application/x-www-form-urlencoded");
			assertThat(request.body()).contains("target_id_type=user_id", "target_id=7400001");
		});
	}

	@Test
	@DisplayName("카카오가 오류로 답하면 예외 없이 실패를 기록하고, 기록에 어드민 키가 없다")
	void recordsFailureWithoutSecretWhenKakaoFails(CapturedOutput output) {
		KAKAO.failUnlink();

		boolean unlinked = client(ADMIN_KEY, KAKAO.url("/v1/user/unlink")).unlink(74L, "7400001");

		assertThat(unlinked).isFalse();
		assertThat(output).contains("카카오 연결 끊기 실패", "memberId=74", "kakaoUserId=7400001", "status=500")
			.doesNotContain(ADMIN_KEY);
	}

	@Test
	@DisplayName("카카오에 연결하지 못해도 예외 없이 실패를 기록한다")
	void recordsFailureWhenKakaoIsUnreachable(CapturedOutput output) {
		boolean unlinked = client(ADMIN_KEY, "http://127.0.0.1:1/v1/user/unlink").unlink(74L, "7400001");

		assertThat(unlinked).isFalse();
		assertThat(output).contains("카카오 연결 끊기 실패", "memberId=74").doesNotContain(ADMIN_KEY);
	}

	@Test
	@DisplayName("어드민 키가 없으면 요청하지 않고 실패로 기록한다")
	void skipsRequestWithoutAdminKey(CapturedOutput output) {
		boolean unlinked = client("", KAKAO.url("/v1/user/unlink")).unlink(74L, "7400001");

		assertThat(unlinked).isFalse();
		assertThat(KAKAO.unlinkRequests()).isEmpty();
		assertThat(output).contains("카카오 연결 끊기 실패", "KAKAO_ADMIN_KEY");
	}
}
