package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.MutableClock;

class PasswordResetServiceTest {

	private static final Instant START = Instant.parse("2026-12-10T00:00:00Z");
	private final PasswordResetMapper mapper = mock(PasswordResetMapper.class);
	private final LoginService login = mock(LoginService.class);
	private final LoginTokenService tokens = mock(LoginTokenService.class);
	private final PasswordEncoder encoder = mock(PasswordEncoder.class);
	private final MutableClock clock = new MutableClock(START);
	private final PasswordResetService service = new PasswordResetService(mapper, mock(AuthMailSender.class),
		encoder, tokens, login, new PasswordResetProperties("http://localhost:5173"), clock);

	@Test
	@DisplayName("계정과 증표를 차례로 잠그고 잠금 해제 뒤 로그인 묶음을 폐기한다")
	void locksAccountBeforeTokenAndUnlocksBeforeRevoking() {
		var stored = new PasswordResetToken(1, 2, "user@example.com", START.plusSeconds(30), null);
		when(mapper.findByTokenHash(anyString())).thenReturn(stored);
		when(mapper.findLocalAccountMemberIdForUpdate(stored.email())).thenReturn(stored.memberId());
		when(mapper.findByTokenHashForUpdate(anyString())).thenReturn(stored);
		when(encoder.encode(anyString())).thenReturn("hash");
		service.reset("token", "newpassword2");
		var order = inOrder(mapper, login, tokens);
		order.verify(mapper).findLocalAccountMemberIdForUpdate(stored.email());
		order.verify(mapper).findByTokenHashForUpdate(SecretHash.of("token"));
		order.verify(mapper).markUsed(1, START);
		order.verify(login).unlock(any());
		order.verify(tokens).revokeAllFamilies(2);
	}

	@Test
	@DisplayName("잠금을 기다리는 동안 만료된 링크는 비밀번호를 바꾸지 않는다")
	void rejectsTokenExpiredWhileWaitingForLock() {
		var stored = new PasswordResetToken(1, 2, "user@example.com", START.plusSeconds(1), null);
		when(mapper.findByTokenHash(anyString())).thenReturn(stored);
		when(mapper.findLocalAccountMemberIdForUpdate(stored.email())).thenReturn(stored.memberId());
		when(mapper.findByTokenHashForUpdate(anyString())).thenAnswer(invocation -> {
			clock.advance(Duration.ofSeconds(1));
			return stored;
		});
		assertThatThrownBy(() -> service.reset("token", "newpassword2"))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED));
		verify(mapper, never()).markUsed(anyLong(), any());
		verify(mapper, never()).updatePassword(anyLong(), anyString());
	}
}
