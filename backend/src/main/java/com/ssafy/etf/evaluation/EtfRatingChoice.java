package com.ssafy.etf.evaluation;

/**
 * 평가 요청이 원하는 최종 상태 (MVP-D08 보충). 같은 요청을 다시 보내도 결과가 같다.
 */
public enum EtfRatingChoice {
	LIKE,
	DISLIKE,
	/** 평가 없음. 행을 지운다 */
	NONE;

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
