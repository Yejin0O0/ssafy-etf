package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ssafy.etf.global.config.PasswordEncoderConfig;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;

class MemberDeletionTest {
	private final MemberWithdrawalMapper mapper = mock(MemberWithdrawalMapper.class);
	private final PasswordEncoder encoder = PasswordEncoderConfig.bcrypt(4);
	private final MemberDeletion deletion = new MemberDeletion(mapper, encoder);

	private WithdrawalAccount emailAccount() {
		return new WithdrawalAccount("user@example.com", encoder.encode("secret123"), null);
	}

	@Test
	@DisplayName("비밀번호가 맞지 않으면 삭제 쿼리를 실행하지 않는다")
	void rejectsWrongPasswordWithoutDeleting() {
		given(mapper.findAccountForUpdate(1L)).willReturn(emailAccount());
		assertThatThrownBy(() -> deletion.withdraw(1L, "wrong123"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		then(mapper).should(never()).deleteMember(anyLong());
		then(mapper).should(never()).deleteEmailVerification(anyString());
		then(mapper).should(never()).deleteLoginFailure(anyString());
	}

	@Test
	@DisplayName("이메일 계정이 비밀번호 없이 탈퇴하면 INVALID_INPUT(password, REQUIRED)이고 삭제하지 않는다")
	void rejectsEmailAccountWithoutPassword() {
		given(mapper.findAccountForUpdate(1L)).willReturn(emailAccount());
		for (String missing : new String[] {null, "", "   "}) {
			BusinessException ex = catchThrowableOfType(BusinessException.class,
				() -> deletion.withdraw(1L, missing));
			assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
			assertThat(ex.getProperties().get(BusinessException.ERRORS))
				.isEqualTo(List.of(new FieldErrorResponse("password", "REQUIRED", "이메일 계정은 비밀번호가 필요합니다.")));
		}
		then(mapper).should(never()).deleteMember(anyLong());
	}

	@Test
	@DisplayName("회원이 이미 없으면 MEMBER_NOT_FOUND이고 삭제하지 않는다")
	void rejectsMissingMemberWithoutDeleting() {
		assertThatThrownBy(() -> deletion.withdraw(1L, "secret123"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		then(mapper).should(never()).deleteMember(anyLong());
	}

	@Test
	@DisplayName("비밀번호가 맞으면 이메일 보조 기록과 회원을 삭제하고 카카오 회원번호는 없다")
	void deletesEmailRecordsAndMemberAfterPasswordCheck() {
		given(mapper.findAccountForUpdate(1L)).willReturn(emailAccount());
		assertThat(deletion.withdraw(1L, "secret123")).isEmpty();
		then(mapper).should().deleteEmailVerification("user@example.com");
		then(mapper).should().deleteLoginFailure("user@example.com");
		then(mapper).should().deleteMember(1L);
	}

	@Test
	@DisplayName("카카오 계정은 비밀번호 없이 회원을 삭제하고 카카오 회원번호를 돌려준다")
	void deletesKakaoMemberWithoutPassword() {
		given(mapper.findAccountForUpdate(2L)).willReturn(new WithdrawalAccount(null, null, "7400001"));
		assertThat(deletion.withdraw(2L, null)).contains("7400001");
		then(mapper).should().deleteMember(2L);
		then(mapper).should(never()).deleteEmailVerification(any());
		then(mapper).should(never()).deleteLoginFailure(any());
	}
}
