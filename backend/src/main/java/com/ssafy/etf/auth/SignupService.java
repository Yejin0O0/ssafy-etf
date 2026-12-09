package com.ssafy.etf.auth;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.member.MemberService;
import com.ssafy.etf.member.NewEmailMember;
import com.ssafy.etf.member.NewKakaoMember;
import com.ssafy.etf.member.PasswordRule;
import com.ssafy.etf.member.Terms;

/**
 * 이메일·카카오 회원가입 (MVP-A01). 가입하면 바로 로그인 상태가 된다.
 */
@Service
public class SignupService {

	private final EmailVerificationService emailVerificationService;
	private final MemberService memberService;
	private final LoginTokenService loginTokenService;

	public SignupService(EmailVerificationService emailVerificationService, MemberService memberService,
		LoginTokenService loginTokenService) {
		this.emailVerificationService = emailVerificationService;
		this.memberService = memberService;
		this.loginTokenService = loginTokenService;
	}

	/**
	 * 인증 증표의 이메일로 이메일 계정을 만들고 첫 로그인 묶음의 토큰을 준다. 지금 약관 버전과 시각을 저장한다.
	 * 증표 사용 처리는 이 트랜잭션에 들어 있어, 가입이 실패하면 함께 롤백되고 30분 안에 같은 증표로 다시 가입할 수 있다.
	 *
	 * @throws BusinessException 증표가 없거나 무효면 {@code AUTH_VERIFICATION_PROOF_EXPIRED}.
	 *     비밀번호·닉네임 규칙에 맞지 않으면 {@code INVALID_INPUT}. 닉네임이 겹치면 {@code MEMBER_NICKNAME_DUPLICATED}.
	 *     이메일이 이미 가입돼 있으면 {@code MEMBER_EMAIL_DUPLICATED}
	 */
	@Transactional
	public LoginTokens signup(EmailSignup signup) {
		Email email = emailVerificationService.useProof(signup.verificationProof());
		if (!PasswordRule.isValid(signup.password(), email)) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "비밀번호 규칙에 맞지 않습니다.");
		}
		long memberId = memberService.createEmailMember(
			new NewEmailMember(email.value(), signup.password(), signup.nickname(), Terms.CURRENT_VERSION));
		return loginTokenService.issue(memberId, MemberRole.USER);
	}

	/**
	 * 카카오 계정을 만들고 첫 로그인 묶음의 토큰을 준다. 지금 약관 버전과 시각을 저장한다.
	 *
	 * @param kakaoUserId 가입용 쿠키에서 읽은 카카오 회원번호
	 * @throws BusinessException 닉네임 규칙에 맞지 않으면 {@code INVALID_INPUT}. 닉네임이 겹치면
	 *     {@code MEMBER_NICKNAME_DUPLICATED}. 이미 가입한 회원번호면 {@code MEMBER_KAKAO_ACCOUNT_DUPLICATED}
	 */
	@Transactional
	public LoginTokens signupWithKakao(String kakaoUserId, String nickname) {
		long memberId = memberService.createKakaoMember(
			new NewKakaoMember(kakaoUserId, nickname, Terms.CURRENT_VERSION));
		return loginTokenService.issue(memberId, MemberRole.USER);
	}
}
