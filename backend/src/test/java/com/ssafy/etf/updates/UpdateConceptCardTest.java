package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 기본 개념 카드를 주마다 돌린다 (UPD-02, Issue #349).
 */
class UpdateConceptCardTest {

	@Test
	@DisplayName("같은 주(월~일)는 같은 카드이고 다음 주는 다음 카드이며 5주마다 한 바퀴 돈다")
	void rotatesWeekly() {
		LocalDate monday = LocalDate.of(2026, 12, 14);
		UpdateConceptCard card = UpdateConceptCard.ofWeek(monday);

		assertThat(UpdateConceptCard.ofWeek(monday.plusDays(6))).isEqualTo(card);
		assertThat(UpdateConceptCard.ofWeek(monday.minusDays(1))).isNotEqualTo(card);
		UpdateConceptCard next = UpdateConceptCard.values()[(card.ordinal() + 1) % 5];
		assertThat(UpdateConceptCard.ofWeek(monday.plusWeeks(1))).isEqualTo(next);
		assertThat(UpdateConceptCard.ofWeek(monday.plusWeeks(5))).isEqualTo(card);
	}

	@Test
	@DisplayName("세기 시작한 주는 첫 카드(분배금)다")
	void firstWeek() {
		assertThat(UpdateConceptCard.ofWeek(UpdateConceptCard.FIRST_MONDAY.plusDays(3)))
			.isEqualTo(UpdateConceptCard.DISTRIBUTION);
	}
}
