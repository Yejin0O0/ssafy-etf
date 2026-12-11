package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ssafy.etf.global.config.PasswordEncoderConfig;
import com.ssafy.etf.global.exception.BusinessException;

class MemberWithdrawalServiceTest {
	private final MemberWithdrawalMapper mapper = mock(MemberWithdrawalMapper.class);
	private final PasswordEncoder encoder = PasswordEncoderConfig.bcrypt(4);
	private final MemberWithdrawalService service = new MemberWithdrawalService(mapper, encoder);

	@Test
	@DisplayName("비밀번호가 맞지 않으면 삭제 쿼리를 실행하지 않는다")
	void rejectsWrongPasswordWithoutDeleting() {
		given(mapper.findEmailAccountForUpdate(1L)).willReturn(
			new WithdrawalAccount("user@example.com", encoder.encode("secret123")));
		assertThatThrownBy(() -> service.withdraw(1L, "wrong123"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH);
		then(mapper).should(never()).deleteMember(anyLong());
		then(mapper).should(never()).deleteEmailVerification(anyString());
		then(mapper).should(never()).deleteLoginFailure(anyString());
	}

	@Test
	@DisplayName("이메일 계정이 없으면 삭제하지 않는다")
	void rejectsNonEmailAccountWithoutDeleting() {
		assertThatThrownBy(() -> service.withdraw(1L, "secret123"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(MemberErrorCode.MEMBER_WITHDRAWAL_NOT_EMAIL_ACCOUNT);
		then(mapper).should(never()).deleteMember(anyLong());
	}

	@Test
	@DisplayName("비밀번호가 맞으면 이메일 보조 기록과 회원을 삭제한다")
	void deletesEmailRecordsAndMemberAfterPasswordCheck() {
		given(mapper.findEmailAccountForUpdate(1L)).willReturn(
			new WithdrawalAccount("user@example.com", encoder.encode("secret123")));
		service.withdraw(1L, "secret123");
		then(mapper).should().deleteEmailVerification("user@example.com");
		then(mapper).should().deleteLoginFailure("user@example.com");
		then(mapper).should().deleteMember(1L);
	}
}
