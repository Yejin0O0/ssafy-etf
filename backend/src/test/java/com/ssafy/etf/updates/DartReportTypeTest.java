package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * DART 받는 유형 판정 (UPD-07 보충 '받는 유형', Issue #346).
 */
class DartReportTypeTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"영업(잠정)실적(공정공시) |EARNINGS",
		"연결재무제표기준영업(잠정)실적(공정공시)   |EARNINGS",
		"주요사항보고서(유상증자결정)|RIGHTS_OFFERING",
		"주요사항보고서(회사합병결정)|MERGER_SPLIT",
		"주요사항보고서(회사분할결정)|MERGER_SPLIT",
		"주권매매거래정지              (상장폐지 사유발생)|TRADING_HALT",
		"주권매매거래정지해제              (상장폐지에 따른 정리매매 개시)|TRADING_HALT",
		"매매거래정지및정지해제(중요내용공시)|TRADING_HALT",
		"상장폐지결정              (상장폐지 사유)|TRADING_HALT",
		"[기재정정]주요사항보고서(유상증자결정)|RIGHTS_OFFERING",
		"[정정명령부과][첨부추가]주요사항보고서(회사합병결정)|MERGER_SPLIT"})
	@DisplayName("말머리와 뒤 공백을 뗀 보고서명으로 받는 유형을 판정한다")
	void classifiesReceivedTypes(String reportName, UpdateType type) {
		assertThat(DartReportType.classify(reportName)).contains(type);
	}

	@ParameterizedTest
	@ValueSource(strings = {"주요사항보고서(자기주식취득결정)",
		"연결재무제표기준영업(잠정)실적(공정공시)(자회사의 주요경영사항)",
		"유상증자결정(종속회사의주요경영사항)",
		"합병등종료보고서(합병)",
		"기타시장안내              (주가 미달에 따른 상장폐지 우려 관련 안내)"})
	@DisplayName("받는 유형 밖, 자회사·종속회사 주요경영사항, 합병등종료보고서는 받지 않는다")
	void ignoresOtherTypes(String reportName) {
		assertThat(DartReportType.classify(reportName)).isEmpty();
	}

	@Test
	@DisplayName("기재정정·첨부정정·첨부추가 말머리가 있으면 정정이다")
	void detectsCorrection() {
		assertThat(DartReportType.isCorrection("[기재정정]영업(잠정)실적(공정공시)")).isTrue();
		assertThat(DartReportType.isCorrection("[첨부정정]주요사항보고서(회사합병결정)")).isTrue();
		assertThat(DartReportType.isCorrection("[정정명령부과][첨부추가]주요사항보고서(회사합병결정)")).isTrue();
		assertThat(DartReportType.isCorrection("주요사항보고서(유상증자결정)")).isFalse();
	}

	@Test
	@DisplayName("정정 잇기에 쓰는 이름은 말머리와 뒤 공백을 뗀 보고서명이다")
	void normalizedName() {
		assertThat(DartReportType.normalizedName("[기재정정]주요사항보고서(유상증자결정)  "))
			.isEqualTo("주요사항보고서(유상증자결정)");
	}
}
