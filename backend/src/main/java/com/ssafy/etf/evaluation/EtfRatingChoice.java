package com.ssafy.etf.evaluation;

import com.fasterxml.jackson.annotation.JsonCreator;

import tools.jackson.databind.JsonNode;

/**
 * 평가 요청이 원하는 최종 상태 (MVP-D08 보충). 같은 요청을 다시 보내도 결과가 같다.
 */
public enum EtfRatingChoice {
	LIKE,
	DISLIKE,
	/** 평가 없음. 행을 지운다 */
	NONE;

	/**
	 * 요청 본문의 값은 문자열 이름만 받는다. Jackson은 기본으로 숫자를 순서 값으로 읽어 {@code 2}가 {@code NONE}이 되므로 막는다.
	 *
	 * @throws IllegalArgumentException 문자열이 아니거나 정해지지 않은 이름이면. 요청 본문 오류(400 {@code MALFORMED_REQUEST})가 된다
	 */
	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	static EtfRatingChoice fromJson(JsonNode value) {
		if (!value.isString()) {
			throw new IllegalArgumentException("rating은 문자열이어야 합니다.");
		}
		return valueOf(value.stringValue());
	}

	/** 좋아요·별로예요는 보유 확인이 필요하고, 평가 없음은 필요 없다 (MVP-D08) */
	boolean needsHoldingConfirmation() {
		return this != NONE;
	}

	/** 저장할 평가. 평가 없음이면 {@code null} */
	EtfRating toRating() {
		return switch (this) {
			case LIKE -> EtfRating.LIKE;
			case DISLIKE -> EtfRating.DISLIKE;
			case NONE -> null;
		};
	}
}
