package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberDeletion;

class KakaoUnlinkCallbackServiceTest {
	private final MemberDeletion deletion = mock(MemberDeletion.class);

	@Test
	@DisplayName("어드민 키를 설정하지 않았으면 빈 키를 보낸 알림도 UNAUTHORIZED로 거절하고 아무것도 지우지 않는다")
	void rejectsEveryNoticeWhenAdminKeyIsUnset() {
		var service = new KakaoUnlinkCallbackService(properties(""), deletion, Clock.systemUTC());
		for (String header : new String[] {"KakaoAK ", "KakaoAK", null}) {
			BusinessException ex = catchThrowableOfType(BusinessException.class,
				() -> service.handle(header, "7400901"));
			assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.UNAUTHORIZED);
		}
		then(deletion).shouldHaveNoInteractions();
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	@DisplayName("삭제가 실패하면 사람이 찾아 지울 수 있게 카카오 회원번호와 받은 시각을 ERROR로 남기고 예외를 그대로 던진다. 인증 헤더는 남기지 않는다")
	void recordsKakaoUserIdWhenDeletionFails(CapturedOutput output) {
		var failure = new DataAccessResourceFailureException("db down");
		given(deletion.deleteKakaoMember(eq("7400901"), any())).willThrow(failure);
		Instant receivedAt = Instant.parse("2026-12-11T00:00:00Z");
		var service = new KakaoUnlinkCallbackService(properties("test-admin-key"), deletion,
			Clock.fixed(receivedAt, ZoneOffset.UTC));

		assertThatThrownBy(() -> service.handle("KakaoAK test-admin-key", "7400901")).isSameAs(failure);

		// 받은 시각이 있어야 사람이 지울 때도 그 뒤에 다시 가입한 계정을 건드리지 않는다
		assertThat(output).contains("ERROR").contains("kakaoUserId=7400901, receivedAt=2026-12-11T00:00:00Z")
			.doesNotContain("test-admin-key");
	}

	@Test
	@DisplayName("알림을 받은 시각보다 뒤에 연결된 계정은 지우지 않도록 받은 시각을 삭제에 넘긴다")
	void passesReceivedTimeToDeletion() {
		Instant receivedAt = Instant.parse("2026-12-11T00:00:00Z");
		var service = new KakaoUnlinkCallbackService(properties("test-admin-key"), deletion,
			Clock.fixed(receivedAt, ZoneOffset.UTC));

		service.handle("KakaoAK test-admin-key", "7400901");

		then(deletion).should().deleteKakaoMember("7400901", receivedAt);
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	@DisplayName("삭제 전에 받은 기록을 남겨, 처리 중 서버가 멈춰도 처리 기록이 없는 수신으로 미완료 알림을 찾을 수 있다")
	void recordsReceiptBeforeDeletion(CapturedOutput output) {
		Instant receivedAt = Instant.parse("2026-12-11T00:00:00Z");
		given(deletion.deleteKakaoMember(eq("7400901"), any())).willAnswer(invocation -> {
			assertThat(output).contains("알림을 받았다. kakaoUserId=7400901, receivedAt=2026-12-11T00:00:00Z")
				.doesNotContain("알림을 처리했다");
			return true;
		});
		var service = new KakaoUnlinkCallbackService(properties("test-admin-key"), deletion,
			Clock.fixed(receivedAt, ZoneOffset.UTC));

		service.handle("KakaoAK test-admin-key", "7400901");

		assertThat(output).contains("알림을 처리했다. kakaoUserId=7400901, receivedAt=2026-12-11T00:00:00Z, deleted=true");
	}

	private static KakaoProperties properties(String adminKey) {
		return new KakaoProperties("", "", "", "", "", "", adminKey, "");
	}
}
