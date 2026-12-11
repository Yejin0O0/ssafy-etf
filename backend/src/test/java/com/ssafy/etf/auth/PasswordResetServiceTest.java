package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionOperations;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.MutableClock;

@ExtendWith(OutputCaptureExtension.class)
class PasswordResetServiceTest {

	private static final Instant START = Instant.parse("2026-12-10T00:00:00Z");
	private final PasswordResetMapper mapper = mock(PasswordResetMapper.class);
	private final LoginService login = mock(LoginService.class);
	private final LoginTokenService tokens = mock(LoginTokenService.class);
	private final PasswordEncoder encoder = mock(PasswordEncoder.class);
	private final MutableClock clock = new MutableClock(START);
	private final AuthMailSender mailSender = mock(AuthMailSender.class);
	private final PasswordResetService service = serviceWith(Runnable::run);

	private PasswordResetService serviceWith(Executor mailExecutor) {
		return new PasswordResetService(mapper, mailSender, encoder, tokens, login,
			new PasswordResetProperties("http://localhost:5173"), clock, TransactionOperations.withoutTransaction(),
			mailExecutor);
	}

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
		order.verify(mapper).invalidateIssuedTokens(2, START);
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
		verify(mapper, never()).invalidateIssuedTokens(anyLong(), any());
		verify(mapper, never()).updatePassword(anyLong(), anyString());
	}

	@Test
	@DisplayName("재설정 메일을 보낸 뒤 계정 행을 먼저 잠그고 이전 링크를 지운다")
	void deletesOnlyEarlierLinksAfterMailSucceeds() {
		stubUsableLink();
		when(mapper.findLocalAccountMemberIdForUpdate("user@example.com")).thenReturn(2L);

		service.request("user@example.com");

		String tokenHash = insertedTokenHash();
		var order = inOrder(mapper, mailSender);
		order.verify(mapper).findLocalAccountMemberIdForUpdate("user@example.com");
		order.verify(mailSender).sendPasswordResetLink(any(), anyString());
		order.verify(mapper).findLocalAccountMemberIdForUpdate("user@example.com");
		order.verify(mapper).deleteOthersCreatedBefore(2, tokenHash, START);
		verify(mapper, never()).deleteByTokenHash(anyString());
	}

	@Test
	@DisplayName("재설정 메일을 보내지 못하면 이번 요청의 링크만 지우고 이전 링크는 건드리지 않는다")
	void deletesOnlyThisLinkWhenMailFails(CapturedOutput output) {
		stubUsableLink();
		when(mapper.findLocalAccountMemberIdForUpdate("user@example.com")).thenReturn(2L);
		willThrow(new MailDeliveryException("메일을 보내지 못했습니다. type=password-reset", null))
			.given(mailSender).sendPasswordResetLink(any(), anyString());

		assertThatCode(() -> service.request("user@example.com")).doesNotThrowAnyException();

		String tokenHash = insertedTokenHash();
		verify(mapper).deleteByTokenHash(tokenHash);
		verify(mapper, never()).deleteOthersCreatedBefore(anyLong(), anyString(), any());
		assertNoSecretLogged(output);
	}

	@Test
	@DisplayName("발송 대기열이 거절해도 예외 없이 이번 요청의 링크만 지운다")
	void deletesOnlyThisLinkWhenQueueRejects(CapturedOutput output) {
		when(mapper.findLocalAccountMemberIdForUpdate("user@example.com")).thenReturn(2L);
		PasswordResetService rejecting = serviceWith(task -> {
			throw new TaskRejectedException("가득 참");
		});

		assertThatCode(() -> rejecting.request("user@example.com")).doesNotThrowAnyException();

		String tokenHash = insertedTokenHash();
		verify(mapper).deleteByTokenHash(tokenHash);
		verify(mailSender, never()).sendPasswordResetLink(any(), anyString());
		assertNoSecretLogged(output);
	}

	@Test
	@DisplayName("발송부가 예기치 않은 예외를 던져도 이번 요청의 링크만 지우고 링크는 로그에 남기지 않는다")
	void deletesOnlyThisLinkWhenSenderThrowsUnexpectedly(CapturedOutput output) {
		stubUsableLink();
		when(mapper.findLocalAccountMemberIdForUpdate("user@example.com")).thenReturn(2L);
		ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
		willThrow(new IllegalStateException("user@example.com 실패"))
			.given(mailSender).sendPasswordResetLink(any(), link.capture());

		assertThatCode(() -> service.request("user@example.com")).doesNotThrowAnyException();

		String tokenHash = insertedTokenHash();
		verify(mapper).deleteByTokenHash(tokenHash);
		assertThat(output).doesNotContain(link.getValue());
		assertNoSecretLogged(output);
	}

	private void stubUsableLink() {
		when(mapper.findByTokenHash(anyString()))
			.thenReturn(new PasswordResetToken(1, 2, "user@example.com", START.plusSeconds(30), null));
	}

	private String insertedTokenHash() {
		ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
		verify(mapper).insert(eq(2L), hash.capture(), eq(START.plus(PasswordResetService.TOKEN_TTL)), eq(START));
		return hash.getValue();
	}

	private static void assertNoSecretLogged(CapturedOutput output) {
		assertThat(output).doesNotContain("user@example.com").doesNotContain("token=");
	}
}
