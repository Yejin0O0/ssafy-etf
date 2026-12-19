package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * DART 공시검색 응답 해석 (data-pipeline.md 'ETF 소식 수집', Issue #346). 응답은 실제 형식을 흉내 낸 가짜 값이다.
 */
class DartResponsesTest {

	@Test
	@DisplayName("자료 없음(013)은 빈 결과지만, 성공(000) 응답에 목록이나 쪽수가 없으면 검증 실패(④)다")
	void successWithoutListIsValidationFailure() {
		assertThat(DartResponses.parseList("{\"status\":\"013\",\"message\":\"조회된 데이타가 없습니다.\"}").disclosures())
			.isEmpty();

		assertThatThrownBy(() -> DartResponses.parseList("{\"status\":\"000\",\"total_page\":1}"))
			.isInstanceOfSatisfying(UpdateCallException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.VALIDATION));
		assertThatThrownBy(() -> DartResponses.parseList("{\"status\":\"000\",\"list\":[]}"))
			.isInstanceOfSatisfying(UpdateCallException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.VALIDATION));
	}
}
