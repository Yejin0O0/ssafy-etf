package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ssafy.etf.global.config.PasswordEncoderConfig;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class MemberServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-07T00:00:00Z");
	private static final String RAW_PASSWORD = "secretPass123";

	@Mock
	private MemberMapper memberMapper;

	private final PasswordEncoder passwordEncoder = PasswordEncoderConfig.bcrypt(4);
	private MemberService memberService;

	@BeforeEach
	void setUp() {
		memberService = new MemberService(memberMapper, passwordEncoder, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	@DisplayName("이메일 계정은 정규화한 이메일로 저장한다")
	void storesNormalizedEmail() {
		givenInsertedMemberId(1L);

		memberService.createEmailMember(new NewEmailMember(" User@Example.com ", RAW_PASSWORD, "투자자", "v1"));

		then(memberMapper).should().insertLocalAccount(eq(1L), eq("user@example.com"), anyString(), eq(NOW));
	}

	@Test
	@DisplayName("이미 가입한 이메일이면 MEMBER_EMAIL_DUPLICATED이고 아무것도 저장하지 않는다")
	void rejectsDuplicatedEmail() {
		given(memberMapper.existsLocalAccountByEmail("user@example.com")).willReturn(true);

		assertThatThrownBy(() -> memberService.createEmailMember(
			new NewEmailMember("USER@example.com", RAW_PASSWORD, "투자자", "v1")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_EMAIL_DUPLICATED));
		then(memberMapper).should(never()).insertMember(any());
	}

	@Test
	@DisplayName("동시에 같은 이메일로 가입해 DB 제약에 걸려도 MEMBER_EMAIL_DUPLICATED")
	void mapsEmailUniqueViolation() {
		givenInsertedMemberId(1L);
		willThrow(new DuplicateKeyException("uk_local_account_email")).given(memberMapper)
			.insertLocalAccount(anyLong(), anyString(), anyString(), any());

		assertThatThrownBy(() -> memberService.createEmailMember(
			new NewEmailMember("user@example.com", RAW_PASSWORD, "투자자", "v1")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_EMAIL_DUPLICATED));
	}

	@Test
	@DisplayName("비밀번호는 BCrypt 해시로만 저장하고 원문은 저장·기록하지 않는다")
	void storesOnlyPasswordHash(CapturedOutput output) {
		givenInsertedMemberId(1L);

		memberService.createEmailMember(new NewEmailMember("user@example.com", RAW_PASSWORD, "투자자", "v1"));

		ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
		then(memberMapper).should().insertLocalAccount(eq(1L), anyString(), hash.capture(), any());
		assertThat(hash.getValue()).isNotEqualTo(RAW_PASSWORD).doesNotContain(RAW_PASSWORD).startsWith("$2");
		assertThat(passwordEncoder.matches(RAW_PASSWORD, hash.getValue())).isTrue();
		assertThat(output.getAll()).doesNotContain(RAW_PASSWORD);
	}

	@Test
	@DisplayName("Etf가 있으면 etf로 가입할 수 없다(MEMBER_NICKNAME_DUPLICATED)")
	void rejectsNicknameDuplicatedIgnoringCase() {
		given(memberMapper.existsByNickname("etf")).willReturn(true);

		assertThatThrownBy(() -> memberService.createKakaoMember(new NewKakaoMember("1234567890", "etf", "v1")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED));
	}

	@Test
	@DisplayName("동시에 같은 닉네임으로 가입해 DB 제약에 걸려도 MEMBER_NICKNAME_DUPLICATED")
	void mapsNicknameUniqueViolation() {
		willThrow(new DuplicateKeyException("uk_member_nickname")).given(memberMapper).insertMember(any());

		assertThatThrownBy(() -> memberService.createKakaoMember(new NewKakaoMember("1234567890", "etf", "v1")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED));
	}

	@Test
	@DisplayName("동시에 같은 카카오 회원번호로 가입해 DB 제약에 걸리면 MEMBER_KAKAO_ACCOUNT_DUPLICATED")
	void mapsKakaoUniqueViolation() {
		givenInsertedMemberId(1L);
		willThrow(new DuplicateKeyException("Duplicate entry 'KAKAO-1234567890'")).given(memberMapper)
			.insertSocialAccount(anyLong(), any(), anyString(), any());

		assertThatThrownBy(() -> memberService.createKakaoMember(new NewKakaoMember("1234567890", "투자자", "v1")))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_KAKAO_ACCOUNT_DUPLICATED);
				assertThat(ex.getMessage()).doesNotContain("1234567890");
			});
	}

	@Test
	@DisplayName("형식이 틀린 닉네임으로는 가입할 수 없다(INVALID_INPUT)")
	void rejectsInvalidNicknameOnCreate() {
		assertThatThrownBy(() -> memberService.createKakaoMember(new NewKakaoMember("1234567890", "a", "v1")))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		then(memberMapper).should(never()).insertMember(any());
	}

	@Test
	@DisplayName("카카오 계정은 카카오 회원번호로 저장하고 약관 버전과 시각을 남긴다")
	void storesKakaoAccount() {
		givenInsertedMemberId(7L);

		long memberId = memberService.createKakaoMember(new NewKakaoMember("1234567890", "카카오회원", "v1"));

		assertThat(memberId).isEqualTo(7L);
		ArgumentCaptor<NewMemberRow> row = ArgumentCaptor.forClass(NewMemberRow.class);
		then(memberMapper).should().insertMember(row.capture());
		assertThat(row.getValue().getTermsVersion()).isEqualTo("v1");
		assertThat(row.getValue().getTermsAgreedAt()).isEqualTo(NOW);
		assertThat(row.getValue().getRole()).isEqualTo(MemberRole.USER);
		then(memberMapper).should().insertSocialAccount(7L, SocialProvider.KAKAO, "1234567890", NOW);
	}

	@Test
	@DisplayName("닉네임 사용 가능 여부: 규칙 위반이면 그 이유, Etf가 있으면 etf는 DUPLICATED")
	void checksNicknameAvailability() {
		given(memberMapper.existsByNickname("etf")).willReturn(true);

		assertThat(memberService.checkNickname("a")).isEqualTo(NicknameAvailability.unavailable(
			NicknameUnavailableReason.TOO_SHORT));
		assertThat(memberService.checkNickname("열한글자닉네임입니다요")).isEqualTo(NicknameAvailability.unavailable(
			NicknameUnavailableReason.TOO_LONG));
		assertThat(memberService.checkNickname("etf!")).isEqualTo(NicknameAvailability.unavailable(
			NicknameUnavailableReason.INVALID_FORMAT));
		assertThat(memberService.checkNickname("etf")).isEqualTo(NicknameAvailability.unavailable(
			NicknameUnavailableReason.DUPLICATED));
		assertThat(memberService.checkNickname("투자자")).isEqualTo(NicknameAvailability.AVAILABLE);
	}

	@Test
	@DisplayName("내 정보: 없는 회원이면 MEMBER_NOT_FOUND")
	void failsMyInfoForMissingMember() {
		given(memberMapper.findMyInfo(1L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> memberService.getMyInfo(1L))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
	}

	@Test
	@DisplayName("닉네임 변경: 새 닉네임을 저장하고 바뀐 내 정보를 준다")
	void changesNickname() {
		given(memberMapper.updateNickname(1L, "새닉네임", NOW)).willReturn(1);
		MyInfo changed = new MyInfo(1L, "새닉네임", LoginType.EMAIL, "user@example.com", 0, 0);
		given(memberMapper.findMyInfo(1L)).willReturn(Optional.of(changed));

		assertThat(memberService.changeNickname(1L, "새닉네임")).isEqualTo(changed);
		then(memberMapper).should().updateNickname(1L, "새닉네임", NOW);
	}

	@Test
	@DisplayName("닉네임 변경: 형식이 틀리면 INVALID_INPUT이고 저장하지 않는다")
	void rejectsInvalidNicknameOnChange() {
		for (String nickname : new String[] {"a", "열한글자닉네임입니다요", "etf!"}) {
			assertThatThrownBy(() -> memberService.changeNickname(1L, nickname))
				.isInstanceOfSatisfying(BusinessException.class,
					ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		}
		then(memberMapper).should(never()).updateNickname(anyLong(), anyString(), any());
	}

	@Test
	@DisplayName("닉네임 변경: 다른 회원이 Etf를 쓰면 etf로 바꿀 수 없다(MEMBER_NICKNAME_DUPLICATED)")
	void rejectsNicknameOfOtherMemberOnChange() {
		given(memberMapper.existsByNicknameOfOtherMember("etf", 1L)).willReturn(true);

		assertThatThrownBy(() -> memberService.changeNickname(1L, "etf"))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED));
		then(memberMapper).should(never()).updateNickname(anyLong(), anyString(), any());
	}

	@Test
	@DisplayName("닉네임 변경: 내 닉네임 Etf는 중복으로 보지 않아 영문 대소문자만 바꿔 ETF로 저장한다")
	void allowsCaseOnlyChangeOfOwnNickname() {
		given(memberMapper.existsByNicknameOfOtherMember("ETF", 1L)).willReturn(false);
		given(memberMapper.updateNickname(1L, "ETF", NOW)).willReturn(1);
		given(memberMapper.findMyInfo(1L))
			.willReturn(Optional.of(new MyInfo(1L, "ETF", LoginType.KAKAO, null, 0, 0)));

		assertThat(memberService.changeNickname(1L, "ETF").nickname()).isEqualTo("ETF");
	}

	@Test
	@DisplayName("닉네임 변경: 동시에 같은 닉네임으로 바꿔 DB 제약에 걸려도 MEMBER_NICKNAME_DUPLICATED")
	void mapsNicknameUniqueViolationOnChange() {
		willThrow(new DuplicateKeyException("uk_member_nickname")).given(memberMapper)
			.updateNickname(1L, "투자자", NOW);

		assertThatThrownBy(() -> memberService.changeNickname(1L, "투자자"))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED));
	}

	@Test
	@DisplayName("닉네임 변경: 회원이 없으면(탈퇴) MEMBER_NOT_FOUND")
	void failsNicknameChangeForMissingMember() {
		given(memberMapper.updateNickname(1L, "투자자", NOW)).willReturn(0);

		assertThatThrownBy(() -> memberService.changeNickname(1L, "투자자"))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND));
	}

	private void givenInsertedMemberId(long id) {
		willAnswer(invocation -> {
			invocation.<NewMemberRow>getArgument(0).setId(id);
			return null;
		}).given(memberMapper).insertMember(any());
	}
}
