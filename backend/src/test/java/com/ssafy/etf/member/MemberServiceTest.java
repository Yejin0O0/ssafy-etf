package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ssafy.etf.global.exception.BusinessException;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class MemberServiceTest {

	private static final String RAW_PASSWORD = "plainPassword123";
	private static final Instant NOW = Instant.parse("2026-12-07T00:00:00Z");

	@Mock
	private MemberMapper memberMapper;

	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
	private MemberService memberService;

	@BeforeEach
	void setUp() {
		memberService = new MemberService(memberMapper, passwordEncoder, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	@DisplayName("대소문자만 다른 이메일로 다시 만들면 MEMBER_EMAIL_DUPLICATED다")
	void rejectsDuplicateEmailIgnoringCase() {
		given(memberMapper.existsLocalAccountByEmail("user@example.com")).willReturn(true);

		assertThatThrownBy(() -> memberService.createLocalAccount(newAccount("User@Example.com ", "새회원")))
			.isInstanceOf(BusinessException.class)
			.extracting(ex -> ((BusinessException)ex).getErrorCode())
			.isEqualTo(MemberErrorCode.MEMBER_EMAIL_DUPLICATED);
		then(memberMapper).should(never()).insertMember(any());
	}

	@Test
	@DisplayName("이미 쓰는 닉네임으로 만들면 MEMBER_NICKNAME_DUPLICATED다")
	void rejectsDuplicateNickname() {
		given(memberMapper.existsNickname("etf")).willReturn(true);

		assertThatThrownBy(() -> memberService.createLocalAccount(newAccount("user@example.com", "etf")))
			.extracting(ex -> ((BusinessException)ex).getErrorCode())
			.isEqualTo(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED);
	}

	@Test
	@DisplayName("비밀번호는 해시로만 저장하고 원문은 로그에 남기지 않는다")
	void storesOnlyPasswordHashAndNeverLogsRawPassword(CapturedOutput output) {
		givenInsertedMemberId(7L);

		memberService.createLocalAccount(newAccount("User@Example.com", "새회원"));

		ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
		then(memberMapper).should().insertLocalAccount(eq(7L), eq("user@example.com"), hash.capture(), eq(NOW));
		assertThat(hash.getValue()).isNotEqualTo(RAW_PASSWORD).startsWith("$2");
		assertThat(passwordEncoder.matches(RAW_PASSWORD, hash.getValue())).isTrue();
		assertThat(output.getAll()).doesNotContain(RAW_PASSWORD);
	}

	@Test
	@DisplayName("계정 생성 요청을 문자열로 바꿔도 비밀번호 원문이 나오지 않는다")
	void hidesRawPasswordInToString() {
		assertThat(newAccount("user@example.com", "새회원").toString()).doesNotContain(RAW_PASSWORD);
	}

	@Test
	@DisplayName("이미 있는 카카오 회원번호면 새 계정을 만들지 않고 기존 회원을 쓴다")
	void reusesExistingKakaoAccount() {
		given(memberMapper.findMemberIdBySocialAccount(SocialProvider.KAKAO, "42"))
			.willReturn(java.util.Optional.of(3L));

		long memberId = memberService.findOrCreateKakaoMember("42", "카카오회원", "2026-12-01");

		assertThat(memberId).isEqualTo(3L);
		then(memberMapper).should(never()).insertMember(any());
		then(memberMapper).should(never()).insertSocialAccount(anyLong(), any(), any(), any());
	}

	@Test
	@DisplayName("처음 온 카카오 회원번호면 회원과 카카오 계정을 만든다")
	void createsKakaoAccountForNewKakaoUserId() {
		givenInsertedMemberId(9L);

		long memberId = memberService.findOrCreateKakaoMember("42", "카카오회원", "2026-12-01");

		assertThat(memberId).isEqualTo(9L);
		then(memberMapper).should().insertSocialAccount(9L, SocialProvider.KAKAO, "42", NOW);
	}

	@Test
	@DisplayName("Etf가 있으면 etf는 쓸 수 없고 이유는 DUPLICATED다")
	void reportsDuplicatedNicknameIgnoringCase() {
		given(memberMapper.existsNickname("etf")).willReturn(true);

		assertThat(memberService.checkNickname("etf")).contains(NicknameUnavailableReason.DUPLICATED);
	}

	@Test
	@DisplayName("형식이 틀린 닉네임은 DB를 보지 않고 그 이유를 준다")
	void reportsFormatViolationBeforeDuplicateCheck() {
		assertThat(memberService.checkNickname("닉 네임")).contains(NicknameUnavailableReason.INVALID_CHARACTER);
		then(memberMapper).should(never()).existsNickname(any());
	}

	private NewLocalAccount newAccount(String email, String nickname) {
		return new NewLocalAccount(Email.of(email), RAW_PASSWORD, nickname, "2026-12-01");
	}

	private void givenInsertedMemberId(long id) {
		willAnswer(invocation -> {
			NewMemberRow row = invocation.getArgument(0);
			row.setId(id);
			return null;
		}).given(memberMapper).insertMember(any());
	}
}
