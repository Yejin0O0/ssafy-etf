package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 유형 이름 리소스 (테스트 콘텐츠 3절). 채점이 만들 수 있는 유형 코드가 모두 있어야 공유 링크 미리보기가 비지 않는다.
 */
class RiskProfileTypesTest {

	@Test
	@DisplayName("채점이 만들 수 있는 8개 유형 코드가 유형 이름 리소스에 모두 있다")
	void coversEveryScoredType() {
		RiskProfileQuestions questions = RiskProfileQuestions.load();
		List<Set<String>> sides = new ArrayList<>();
		for (String axis : List.of("SWING", "BASKET", "PAYOUT")) {
			Set<String> axisSides = new LinkedHashSet<>();
			questions.questions().stream()
				.filter(question -> axis.equals(question.axis()))
				.flatMap(question -> question.options().stream())
				.map(RiskProfileQuestions.Option::side)
				.filter(Objects::nonNull)
				.forEach(axisSides::add);
			sides.add(axisSides);
		}
		Set<String> scored = new LinkedHashSet<>();
		for (String swing : sides.get(0)) {
			for (String basket : sides.get(1)) {
				for (String payout : sides.get(2)) {
					scored.add(swing + "-" + basket + "-" + payout);
				}
			}
		}

		assertThat(scored).hasSize(8);
		assertThat(RiskProfileTypes.load().types()).containsOnlyKeys(scored);
	}

	@Test
	@DisplayName("유형 이름은 콘텐츠 3절과 같다")
	void namesFollowContent() {
		RiskProfileTypes types = RiskProfileTypes.load();

		assertThat(types.find("S-M-I")).hasValueSatisfying(type -> assertThat(type.name()).isEqualTo("차곡차곡 수집가"));
		assertThat(types.find("D-T-G")).hasValueSatisfying(type -> assertThat(type.name()).isEqualTo("느긋한 탐험가"));
		assertThat(types.find("X-Y-Z")).isEmpty();
	}
}
