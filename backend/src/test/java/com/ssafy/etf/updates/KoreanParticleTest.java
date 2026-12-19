package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * ETF 변화 템플릿의 조사 (updates-content.md 3절). 끝 기호를 건너뛰고 한글·숫자·영문의 끝소리로 고른다.
 */
class KoreanParticleTest {

	@ParameterizedTest(name = "{0} → {1}, {2}, {3}")
	@CsvSource(delimiter = '|', textBlock = """
		새 이름        | 이 | 을 | 으로
		가짜 ETF       | 가 | 를 | 로
		KRX 새 지수    | 가 | 를 | 로
		코스피 200     | 이 | 을 | 으로
		나스닥100(H)   | 가 | 를 | 로
		KOSPI         | 가 | 를 | 로
		S&P500 ETF    | 가 | 를 | 로
		미국채 10년     | 이 | 을 | 으로
		미국 S&P 7     | 이 | 을 | 로
		TOP10 GOLD    | 가 | 를 | 로
		""")
	@DisplayName("주격·목적격·방향 조사를 앞말 끝소리에 맞춘다(받침 ㄹ은 '로')")
	void picksParticleByFinalSound(String word, String subject, String object, String direction) {
		assertThat(KoreanParticle.subject(word)).isEqualTo(subject);
		assertThat(KoreanParticle.object(word)).isEqualTo(object);
		assertThat(KoreanParticle.direction(word)).isEqualTo(direction);
	}
}
