package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.auth.KakaoUnlinkClient;
import com.ssafy.etf.global.exception.BusinessException;

class MemberWithdrawalServiceTest {
	private final MemberDeletion deletion = mock(MemberDeletion.class);
	private final KakaoUnlinkClient unlink = mock(KakaoUnlinkClient.class);
	private final MemberWithdrawalService service = new MemberWithdrawalService(deletion, unlink);

	@Test
	@DisplayName("카카오 회원은 국내 삭제가 끝난 뒤 카카오 연결 끊기를 요청한다")
	void unlinksKakaoAfterDeletion() {
		given(deletion.withdraw(2L, null)).willReturn(Optional.of("7400001"));
		service.withdraw(2L, null);
		var order = inOrder(deletion, unlink);
		order.verify(deletion).confirmPassword(2L, null);
		order.verify(deletion).withdraw(2L, null);
		order.verify(unlink).unlink(2L, "7400001");
	}

	@Test
	@DisplayName("이메일 회원은 카카오 연결 끊기를 요청하지 않는다")
	void doesNotUnlinkEmailMember() {
		given(deletion.confirmPassword(1L, "secret123")).willReturn("hash");
		given(deletion.withdraw(1L, "hash")).willReturn(Optional.empty());
		service.withdraw(1L, "secret123");
		then(deletion).should().withdraw(1L, "hash");
		then(unlink).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("비밀번호 확인이 실패하면 삭제하지 않는다")
	void doesNotDeleteWhenPasswordCheckFails() {
		given(deletion.confirmPassword(1L, "wrong123")).willThrow(
			new BusinessException(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH, "비밀번호가 맞지 않습니다."));
		assertThatThrownBy(() -> service.withdraw(1L, "wrong123")).isInstanceOf(BusinessException.class);
		then(deletion).should(never()).withdraw(anyLong(), any());
		then(unlink).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("국내 삭제가 실패하면 카카오 연결 끊기를 요청하지 않는다")
	void doesNotUnlinkWhenDeletionFails() {
		given(deletion.withdraw(2L, null)).willThrow(new IllegalStateException("db"));
		assertThatThrownBy(() -> service.withdraw(2L, null)).isInstanceOf(IllegalStateException.class);
		then(unlink).shouldHaveNoInteractions();
	}
}
