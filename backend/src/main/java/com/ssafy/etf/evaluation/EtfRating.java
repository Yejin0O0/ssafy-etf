package com.ssafy.etf.evaluation;

/**
 * 회원이 남긴 평가 (MVP-D08). 저장하는 값이다. 평가 없음은 행이 없는 상태라 값이 아니다({@link EtfRatingChoice#NONE}).
 */
public enum EtfRating {
	LIKE,
	DISLIKE
}
