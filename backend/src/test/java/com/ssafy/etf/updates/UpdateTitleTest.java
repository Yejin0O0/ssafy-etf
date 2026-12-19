package com.ssafy.etf.updates;

import static com.ssafy.etf.updates.UpdateBoardFixture.*;
import static org.assertj.core.api.Assertions.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 소식의 화면용 제목 (updates-content.md 4절, Issue #349). 값은 모두 가짜다.
 */
class UpdateTitleTest {

	private final UpdateBoardFixture fx = new UpdateBoardFixture();

	@Test
	@DisplayName("SEC 제목은 저장된 원래 값(8-K 2.02, 9.01)이 아니라 회사명과 항목 이름이다")
	void secTitle() {
		UpdateCompany us = fx.usCompany("FAKE", "9999901", "Fake Corp");
		LocalDateTime at = LocalDateTime.of(2026, 12, 16, 21, 0);

		assertThat(UpdateTitle.of(sec(1, us, "9999901", "8-K 2.02, 9.01", TODAY, at), "Fake Corp"))
			.isEqualTo("Fake Corp 실적 발표 (8-K)")
			.doesNotContain("2.02");
		assertThat(UpdateTitle.of(sec(2, us, "9999901", "8-K/A 1.03, 2.01", TODAY, at), "Fake Corp"))
			.isEqualTo("Fake Corp 인수·처분 완료 (8-K) (정정)");
		assertThat(UpdateTitle.of(sec(3, us, "9999901", "8-K 1.03", TODAY, at), null)).isEqualTo("파산·법정관리 (8-K)");
	}

	@Test
	@DisplayName("DART 제목은 회사명과 말머리를 뗀 보고서명이고, 정정 공시는 (정정)을 붙인다")
	void dartTitle() {
		UpdateCompany kr = fx.krCompany("000010", "가짜회사");
		UpdateViewRow row = dart(1, kr, TODAY);
		UpdateViewRow correction = new UpdateViewRow(2, UpdateSource.DART, UpdateType.EARNINGS,
			"[기재정정]영업(잠정)실적(공정공시) ", TODAY, null, "u", UpdateTargetKind.COMPANY, kr.id(), kr.name(),
			kr.market(), kr.companyKey(), null, null, null, null, 1L, true, UpdateStatus.EXPLAINED, null, null, false);

		assertThat(UpdateTitle.of(row, "가짜회사")).isEqualTo("가짜회사 영업(잠정)실적(공정공시)");
		assertThat(UpdateTitle.of(correction, "가짜회사")).isEqualTo("가짜회사 영업(잠정)실적(공정공시) (정정)");
	}

	@Test
	@DisplayName("ETF 자체 변화와 기준금리는 저장된 템플릿 제목 그대로다")
	void templateTitle() {
		assertThat(UpdateTitle.of(baseRate(1, TODAY), null)).isEqualTo("한국은행 기준금리 동결 (연 9.99%)");
	}
}
