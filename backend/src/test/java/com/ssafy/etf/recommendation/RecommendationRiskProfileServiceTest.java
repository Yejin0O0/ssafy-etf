package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.riskprofile.RiskProfileMemberResult;
import com.ssafy.etf.riskprofile.RiskProfileQuestions;
import com.ssafy.etf.riskprofile.RiskProfileResultService;

/**
 * 추천이 쓰는 투자 성향 테스트 결과 (MVP-L03, MVP-L03 보충, design/risk-level.md 2절, Issue #151).
 */
class RecommendationRiskProfileServiceTest {

	private static final LocalDateTime COMPLETED_AT = LocalDateTime.parse("2026-12-10T00:00:00");

	private final RiskProfileQuestions questions = RiskProfileQuestions.load();
	private final RiskProfileResultService riskProfileResultService = mock(RiskProfileResultService.class);
	private final RecommendationRiskProfileService service = new RecommendationRiskProfileService(questions,
		riskProfileResultService);

	@Test
	@DisplayName("회원의 최신 테스트 결과를 다섯 값과 위험 한도로 바꾼다")
	void memberLatestResult() {
		given(riskProfileResultService.findMemberResult(1L)).willReturn(Optional.of(memberResult("S-M-I", "1~3년",
			"반도체", questions.questionVersion())));

		assertThat(service.forMember(1L)).contains(
			new RecommendationRiskProfile("S", "M", "I", "1~3년", "반도체", 3));
	}

	@Test
	@DisplayName("이전 문항 버전으로 저장된 회원 결과도 다섯 값과 위험 한도로 바꾼다")
	void memberResultOfOldQuestionVersion() {
		given(riskProfileResultService.findMemberResult(1L)).willReturn(Optional.of(memberResult("D-T-G", "3년+",
			"상관없음", questions.questionVersion() - 1)));

		assertThat(service.forMember(1L)).contains(
			new RecommendationRiskProfile("D", "T", "G", "3년+", "상관없음", 1));
	}

	@ParameterizedTest(name = "{0} · {1} → 위험 한도 {2}")
	@CsvSource({
		"S-M-I, 3년+, 2", "D-M-G, 1~3년, 3", "D-T-I, 1년 안, 4", "D-M-I, 3년+, 1", "S-T-G, 1년 안, 4"})
	@DisplayName("비회원이 보낸 유형·투자 기간·관심 분야로 위험 한도를 서버에서 계산한다")
	void guestRiskLimitCalculatedByServer(String profileType, String investmentPeriod, int riskLimit) {
		String[] sides = profileType.split("-");

		assertThat(service.forGuest(profileType, investmentPeriod, "AI·기술")).contains(
			new RecommendationRiskProfile(sides[0], sides[1], sides[2], investmentPeriod, "AI·기술", riskLimit));
	}

	@ParameterizedTest(name = "{0} · {1} · {2}")
	@CsvSource(value = {
		"S-M-I, 1~3년, null", "S-M-I, null, 반도체", "null, 1~3년, 반도체", "null, null, 반도체"}, nullValues = "null")
	@DisplayName("비회원이 세 값 중 일부만 보내면 요청 오류다")
	void guestMissingValueIsInvalid(String profileType, String investmentPeriod, String interestTopic) {
		assertThatThrownBy(() -> service.forGuest(profileType, investmentPeriod, interestTopic))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
	}

	@ParameterizedTest(name = "{0} · {1} · {2}")
	@CsvSource({
		"X-M-I, 1~3년, 반도체", "S-M, 1~3년, 반도체", "S-M-I-G, 1~3년, 반도체", "M-S-I, 1~3년, 반도체",
		"s-m-i, 1~3년, 반도체", "S-M-I, 6개월 안, 반도체", "S-M-I, 1~3년, 바이오", "S-M-I, '', 반도체"})
	@DisplayName("비회원이 허용되지 않은 유형·투자 기간·관심 분야를 보내면 요청 오류다")
	void guestDisallowedValueIsInvalid(String profileType, String investmentPeriod, String interestTopic) {
		assertThatThrownBy(() -> service.forGuest(profileType, investmentPeriod, interestTopic))
			.isInstanceOfSatisfying(BusinessException.class,
				ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("비회원 결과는 서버의 임시 결과를 읽지 않아, 임시 결과가 24시간 뒤 만료돼도 탭의 결과로 추천한다")
	void guestDoesNotReadStoredGuestResult() {
		assertThat(service.forGuest("S-T-G", "1~3년", "2차전지")).isPresent();

		verifyNoInteractions(riskProfileResultService);
	}

	@Test
	@DisplayName("저장된 결과가 없는 회원은 테스트 결과 없음이다")
	void memberWithoutResultHasNoTestResult() {
		given(riskProfileResultService.findMemberResult(1L)).willReturn(Optional.empty());

		assertThat(service.forMember(1L)).isEmpty();
	}

	@Test
	@DisplayName("세 값을 하나도 보내지 않은 비회원은 테스트 결과 없음이다")
	void guestWithoutResultHasNoTestResult() {
		assertThat(service.forGuest(null, null, null)).isEmpty();
	}

	private RiskProfileMemberResult memberResult(String profileType, String investmentPeriod, String interestTopic,
		int questionVersion) {
		return new RiskProfileMemberResult(questions.restore(profileType, investmentPeriod, interestTopic,
			questionVersion), questionVersion, questionVersion != questions.questionVersion(), COMPLETED_AT, 1L);
	}
}
