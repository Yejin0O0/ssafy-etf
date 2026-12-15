package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.auth.LoginService;
import com.ssafy.etf.auth.PasswordAttempt;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;

class MemberDeletionTest {
	private static final String HASH = "stored-hash";

	private final MemberWithdrawalMapper mapper = mock(MemberWithdrawalMapper.class);
	private final LoginService login = mock(LoginService.class);
	private final MemberDeletion deletion = new MemberDeletion(mapper, login);

	private WithdrawalAccount emailAccount() {
		return new WithdrawalAccount("user@example.com", HASH, null);
	}

	private void givenAttempt(String password, PasswordAttempt result) {
		given(login.confirmPassword(Email.of("user@example.com"), password, HASH)).willReturn(result);
	}

	@Test
	@DisplayName("비밀번호가 맞지 않으면 MEMBER_WITHDRAWAL_PASSWORD_MISMATCH이고 삭제 쿼리를 실행하지 않는다")
	void rejectsWrongPasswordWithoutDeleting() {
		given(mapper.findAccount(1L)).willReturn(emailAccount());
		givenAttempt("wrong123", PasswordAttempt.MISMATCH);
		assertThatThrownBy(() -> deletion.confirmPassword(1L, "wrong123"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		then(mapper).should(never()).deleteMember(anyLong());
		then(mapper).should(never()).deleteEmailVerification(anyString());
	}

	@Test
	@DisplayName("로그인 잠금에 걸려 있으면 맞는 비밀번호도 MEMBER_WITHDRAWAL_LOCKED이고 삭제하지 않는다")
	void rejectsLockedAccountWithoutDeleting() {
		given(mapper.findAccount(1L)).willReturn(emailAccount());
		givenAttempt("secret123", PasswordAttempt.LOCKED);
		assertThatThrownBy(() -> deletion.confirmPassword(1L, "secret123"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_LOCKED);
		then(mapper).should(never()).deleteMember(anyLong());
		then(mapper).should(never()).deleteEmailVerification(anyString());
	}

	@Test
	@DisplayName("이메일 계정이 비밀번호 없이 탈퇴하면 INVALID_INPUT(password, REQUIRED)이고 실패로 세지 않는다")
	void rejectsEmailAccountWithoutPassword() {
		given(mapper.findAccount(1L)).willReturn(emailAccount());
		for (String missing : new String[] {null, "", "   "}) {
			BusinessException ex = catchThrowableOfType(BusinessException.class,
				() -> deletion.confirmPassword(1L, missing));
			assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
			assertThat(ex.getProperties().get(BusinessException.ERRORS))
				.isEqualTo(List.of(new FieldErrorResponse("password", "REQUIRED", "이메일 계정은 비밀번호가 필요합니다.")));
		}
		then(mapper).should(never()).deleteMember(anyLong());
		then(login).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("회원이 이미 없으면 MEMBER_NOT_FOUND이고 삭제하지 않는다")
	void rejectsMissingMemberWithoutDeleting() {
		assertThatThrownBy(() -> deletion.confirmPassword(1L, "secret123"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		assertThatThrownBy(() -> deletion.withdraw(1L, HASH))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		then(mapper).should(never()).deleteMember(anyLong());
		then(login).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("비밀번호가 맞으면 확인한 해시를 돌려주고, 확인 단계에서는 아무것도 지우지 않는다")
	void returnsConfirmedHashWithoutDeleting() {
		given(mapper.findAccount(1L)).willReturn(emailAccount());
		givenAttempt("secret123", PasswordAttempt.MATCHED);
		assertThat(deletion.confirmPassword(1L, "secret123")).isEqualTo(HASH);
		then(mapper).should(never()).findAccountForUpdate(anyLong());
		then(mapper).should(never()).deleteMember(anyLong());
	}

	@Test
	@DisplayName("확인한 해시가 지금 해시와 같으면 이메일 인증 기록과 회원을 삭제하고 카카오 회원번호는 없다")
	void deletesEmailRecordsAndMemberWithConfirmedHash() {
		given(mapper.findAccountForUpdate(1L)).willReturn(emailAccount());
		assertThat(deletion.withdraw(1L, HASH)).isEmpty();
		then(mapper).should().deleteEmailVerification("user@example.com");
		then(mapper).should().deleteMember(1L);
		then(login).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("확인 뒤 비밀번호가 바뀌었으면 MEMBER_WITHDRAWAL_PASSWORD_MISMATCH이고 삭제하지 않는다")
	void rejectsDeletionWhenHashChanged() {
		given(mapper.findAccountForUpdate(1L)).willReturn(emailAccount());
		assertThatThrownBy(() -> deletion.withdraw(1L, "older-hash"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		then(mapper).should(never()).deleteMember(anyLong());
	}

	@Test
	@DisplayName("카카오 계정은 비밀번호 확인과 실패 횟수 없이 회원을 삭제하고 카카오 회원번호를 돌려준다")
	void deletesKakaoMemberWithoutPassword() {
		WithdrawalAccount kakao = new WithdrawalAccount(null, null, "7400001");
		given(mapper.findAccount(2L)).willReturn(kakao);
		given(mapper.findAccountForUpdate(2L)).willReturn(kakao);
		assertThat(deletion.confirmPassword(2L, null)).isNull();
		assertThat(deletion.withdraw(2L, null)).contains("7400001");
		then(mapper).should().deleteMember(2L);
		then(mapper).should(never()).deleteEmailVerification(any());
		then(login).shouldHaveNoInteractions();
	}
}
