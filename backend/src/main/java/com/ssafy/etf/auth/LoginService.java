package com.ssafy.etf.auth;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.LocalAccount;
import com.ssafy.etf.member.MemberMapper;

/**
 * 이메일 로그인과 로그인 잠금 (MVP-A02, 인증 설계 04).
 */
@Service
public class LoginService {

	private final MemberMapper memberMapper;
	private final PasswordEncoder passwordEncoder;
	private final LoginTokenService loginTokenService;
	/** 계정이 없을 때도 비밀번호를 한 번 비교해, 응답 시간으로 가입 여부가 드러나지 않게 한다 */
	private final String dummyPasswordHash;

	public LoginService(MemberMapper memberMapper, PasswordEncoder passwordEncoder,
		LoginTokenService loginTokenService) {
		this.memberMapper = memberMapper;
		this.passwordEncoder = passwordEncoder;
		this.loginTokenService = loginTokenService;
		this.dummyPasswordHash = passwordEncoder.encode("not-a-member-password");
	}

	/**
	 * 이메일 계정으로 로그인하고 새 로그인 묶음의 토큰을 준다.
	 *
	 * @throws BusinessException {@code AUTH_LOGIN_FAILED}
	 */
	@Transactional
	public LoginTokens login(String rawEmail, String password) {
		Email email = Email.of(rawEmail);
		Optional<LocalAccount> account = memberMapper.findLocalAccountByEmail(email.value());
		String passwordHash = account.map(LocalAccount::passwordHash).orElse(dummyPasswordHash);
		if (!passwordEncoder.matches(password, passwordHash) || account.isEmpty()) {
			throw new BusinessException(AuthErrorCode.AUTH_LOGIN_FAILED, "이메일 또는 비밀번호가 맞지 않습니다.");
		}
		return loginTokenService.issue(account.get().memberId(), account.get().role());
	}
}
