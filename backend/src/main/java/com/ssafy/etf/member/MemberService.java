package com.ssafy.etf.member;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

/**
 * 회원 계정 저장과 조회 (MVP-A01, MVP-A05). 가입 API(이메일 03, 카카오 05)가 이 서비스로 계정을 만든다.
 */
@Service
public class MemberService {

	private final MemberMapper memberMapper;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;

	public MemberService(MemberMapper memberMapper, PasswordEncoder passwordEncoder, Clock clock) {
		this.memberMapper = memberMapper;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
	}

	/**
	 * 이메일 계정을 만든다. 비밀번호는 BCrypt 해시로만 저장한다.
	 *
	 * @return 새 회원 ID
	 */
	@Transactional
	public long createLocalAccount(NewLocalAccount account) {
		String email = account.email().value();
		if (memberMapper.existsLocalAccountByEmail(email)) {
			throw new BusinessException(MemberErrorCode.MEMBER_EMAIL_DUPLICATED, "이미 가입된 이메일입니다.");
		}
		long memberId = insertMember(account.nickname(), account.termsVersion());
		try {
			memberMapper.insertLocalAccount(memberId, email, passwordEncoder.encode(account.rawPassword()),
				clock.instant());
		} catch (DuplicateKeyException ex) {
			throw new BusinessException(MemberErrorCode.MEMBER_EMAIL_DUPLICATED, "이미 가입된 이메일입니다.");
		}
		return memberId;
	}

	/**
	 * 카카오 회원번호로 회원을 찾고, 없으면 회원과 카카오 계정을 만든다.
	 *
	 * @return 회원 ID
	 */
	@Transactional
	public long findOrCreateKakaoMember(String kakaoUserId, String nickname, String termsVersion) {
		Optional<Long> existing = memberMapper.findMemberIdBySocialAccount(SocialProvider.KAKAO, kakaoUserId);
		if (existing.isPresent()) {
			return existing.get();
		}
		long memberId = insertMember(nickname, termsVersion);
		memberMapper.insertSocialAccount(memberId, SocialProvider.KAKAO, kakaoUserId, clock.instant());
		return memberId;
	}

	/**
	 * @return 쓸 수 없으면 그 이유, 쓸 수 있으면 빈 값
	 */
	@Transactional(readOnly = true)
	public Optional<NicknameUnavailableReason> checkNickname(String nickname) {
		Optional<NicknameUnavailableReason> violation = NicknameRule.check(nickname);
		if (violation.isPresent()) {
			return violation;
		}
		return memberMapper.existsNickname(nickname)
			? Optional.of(NicknameUnavailableReason.DUPLICATED)
			: Optional.empty();
	}

	@Transactional(readOnly = true)
	public MemberProfile getProfile(long memberId) {
		MemberProfile profile = memberMapper.findProfile(memberId);
		if (profile == null) {
			throw new BusinessException(CommonErrorCode.UNAUTHORIZED, "회원을 찾을 수 없습니다.");
		}
		return profile;
	}

	private long insertMember(String nickname, String termsVersion) {
		Optional<NicknameUnavailableReason> reason = checkNickname(nickname);
		if (reason.filter(r -> r == NicknameUnavailableReason.DUPLICATED).isPresent()) {
			throw new BusinessException(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED, "이미 쓰는 닉네임입니다.");
		}
		if (reason.isPresent()) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "닉네임 규칙에 맞지 않습니다: " + reason.get());
		}
		Instant now = clock.instant();
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, termsVersion, now, now);
		try {
			memberMapper.insertMember(row);
		} catch (DuplicateKeyException ex) {
			throw new BusinessException(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED, "이미 쓰는 닉네임입니다.");
		}
		return row.getId();
	}
}
