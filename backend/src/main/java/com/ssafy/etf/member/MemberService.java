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
 * 회원 계정 저장, 조회와 닉네임 변경 (MVP-A01·A05·A11). 한 회원은 이메일 계정과 카카오 계정 중 하나만 가진다(ADR 0003).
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
	 * 이메일 계정 회원을 만든다. 비밀번호는 해시만 저장한다.
	 *
	 * @return 회원 ID
	 */
	@Transactional
	public long createEmailMember(NewEmailMember newMember) {
		Email email = Email.of(newMember.email());
		if (memberMapper.existsLocalAccountByEmail(email.value())) {
			throw emailDuplicated();
		}
		Instant now = clock.instant();
		long memberId = insertMember(newMember.nickname(), newMember.termsVersion(), now);
		String passwordHash = passwordEncoder.encode(newMember.password());
		try {
			memberMapper.insertLocalAccount(memberId, email.value(), passwordHash, now);
		} catch (DuplicateKeyException ex) {
			throw emailDuplicated();
		}
		return memberId;
	}

	/**
	 * 카카오 계정 회원을 만든다. 같은 회원번호의 카카오 계정이 있으면 DB 제약이 막는다.
	 *
	 * @return 회원 ID
	 */
	@Transactional
	public long createKakaoMember(NewKakaoMember newMember) {
		Instant now = clock.instant();
		long memberId = insertMember(newMember.nickname(), newMember.termsVersion(), now);
		try {
			memberMapper.insertSocialAccount(memberId, SocialProvider.KAKAO, newMember.kakaoUserId(), now);
		} catch (DuplicateKeyException ex) {
			// 회원번호가 든 DB 메시지는 남기지 않는다
			throw new BusinessException(MemberErrorCode.MEMBER_KAKAO_ACCOUNT_DUPLICATED, "이미 가입한 카카오 계정입니다.");
		}
		return memberId;
	}

	/** 카카오 회원번호로 가입한 회원을 찾는다. 없으면 처음 들어온 것이다 (MVP-A01) */
	@Transactional(readOnly = true)
	public Optional<KakaoMember> findKakaoMember(String kakaoUserId) {
		return memberMapper.findKakaoMember(kakaoUserId);
	}

	/**
	 * 닉네임 사용 가능 여부. 가입(MVP-A01)이 같은 규칙과 중복 확인을 쓴다.
	 */
	@Transactional(readOnly = true)
	public NicknameAvailability checkNickname(String nickname) {
		Optional<NicknameUnavailableReason> violation = NicknameRule.check(nickname);
		if (violation.isPresent()) {
			return NicknameAvailability.unavailable(violation.get());
		}
		if (memberMapper.existsByNickname(nickname)) {
			return NicknameAvailability.unavailable(NicknameUnavailableReason.DUPLICATED);
		}
		return NicknameAvailability.AVAILABLE;
	}

	@Transactional(readOnly = true)
	public MyInfo getMyInfo(long memberId) {
		return memberMapper.findMyInfo(memberId).orElseThrow(MemberService::memberNotFound);
	}

	/**
	 * 닉네임을 바꾼다 (MVP-A11). 규칙은 가입과 같고, 내 닉네임은 중복으로 보지 않아 영문 대소문자만 바꿀 수 있다.
	 *
	 * @return 바뀐 내 정보
	 */
	@Transactional
	public MyInfo changeNickname(long memberId, String nickname) {
		Optional<NicknameUnavailableReason> violation = NicknameRule.check(nickname);
		if (violation.isPresent()) {
			throw invalidNickname(violation.get());
		}
		if (memberMapper.existsByNicknameOfOtherMember(nickname, memberId)) {
			throw nicknameDuplicated();
		}
		int updated;
		try {
			updated = memberMapper.updateNickname(memberId, nickname, clock.instant());
		} catch (DuplicateKeyException ex) {
			throw nicknameDuplicated();
		}
		if (updated == 0) {
			throw memberNotFound();
		}
		return getMyInfo(memberId);
	}

	private long insertMember(String nickname, String termsVersion, Instant now) {
		NicknameAvailability availability = checkNickname(nickname);
		if (availability.reason() == NicknameUnavailableReason.DUPLICATED) {
			throw nicknameDuplicated();
		}
		if (!availability.available()) {
			throw invalidNickname(availability.reason());
		}
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, termsVersion, now);
		try {
			memberMapper.insertMember(row);
		} catch (DuplicateKeyException ex) {
			throw nicknameDuplicated();
		}
		return row.getId();
	}

	private static BusinessException emailDuplicated() {
		return new BusinessException(MemberErrorCode.MEMBER_EMAIL_DUPLICATED, "이미 가입한 이메일입니다.");
	}

	private static BusinessException memberNotFound() {
		return new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다.");
	}

	private static BusinessException invalidNickname(NicknameUnavailableReason reason) {
		return new BusinessException(CommonErrorCode.INVALID_INPUT, "닉네임 규칙에 맞지 않습니다: " + reason);
	}

	private static BusinessException nicknameDuplicated() {
		return new BusinessException(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED, "이미 쓰는 닉네임입니다.");
	}
}
