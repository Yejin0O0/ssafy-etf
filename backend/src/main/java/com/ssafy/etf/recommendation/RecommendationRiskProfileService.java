package com.ssafy.etf.recommendation;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.ssafy.etf.riskprofile.RiskProfileMemberResult;
import com.ssafy.etf.riskprofile.RiskProfileQuestions;
import com.ssafy.etf.riskprofile.RiskProfileResultService;
import com.ssafy.etf.riskprofile.RiskProfileScore;

/**
 * 회원·비회원의 투자 성향 테스트 결과를 추천이 쓰는 형식으로 바꾼다 (MVP-L03, MVP-L03 보충). 빈 값은 '테스트 결과 없음'이다.
 */
@Service
public class RecommendationRiskProfileService {

	private final RiskProfileQuestions questions;
	private final RiskProfileResultService riskProfileResultService;

	public RecommendationRiskProfileService(RiskProfileQuestions questions,
		RiskProfileResultService riskProfileResultService) {
		this.questions = questions;
		this.riskProfileResultService = riskProfileResultService;
	}

	/**
	 * 회원 계정에 저장된 최신 결과를 읽는다. 위험 한도는 저장한 유형·투자 기간으로 다시 계산한 값이다.
	 *
	 * @return 테스트를 하지 않았거나 회원이 없으면 빈 값(테스트 결과 없음)
	 */
	public Optional<RecommendationRiskProfile> forMember(long memberId) {
		return riskProfileResultService.findMemberResult(memberId)
			.map(RiskProfileMemberResult::score)
			.map(RecommendationRiskProfileService::toProfile);
	}

	/**
	 * 비회원이 추천 요청에 실어 보낸 탭의 결과를 검증하고 위험 한도를 계산한다. 서버의 임시 결과를 읽지 않으므로 임시 결과가 만료돼도
	 * 쓸 수 있다. 입력은 저장하지 않는다.
	 *
	 * @return 세 값을 하나도 보내지 않았으면(탭에 결과가 없으면) 빈 값(테스트 결과 없음)
	 * @throws com.ssafy.etf.global.exception.BusinessException 일부만 보냈거나 허용되지 않은 값이면 {@code INVALID_INPUT}
	 */
	public Optional<RecommendationRiskProfile> forGuest(String profileType, String investmentPeriod,
		String interestTopic) {
		if (profileType == null && investmentPeriod == null && interestTopic == null) {
			return Optional.empty();
		}
		return Optional.of(toProfile(questions.verifyGuestResult(profileType, investmentPeriod, interestTopic)));
	}

	private static RecommendationRiskProfile toProfile(RiskProfileScore score) {
		String[] sides = score.profileType().split("-");
		return new RecommendationRiskProfile(sides[0], sides[1], sides[2], score.investmentPeriod(),
			score.interestTopic(), score.riskLimit());
	}
}
