package com.ssafy.etf.evaluation;

/**
 * ETF 하나의 평가 개수. 실제 평가와 시연용 예시 평가 모두 이 모양으로 읽는다.
 * <p>
 * MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 */
record EtfRatingCountRow(int likeCount, int dislikeCount) {

	static final EtfRatingCountRow EMPTY = new EtfRatingCountRow(0, 0);

	int total() {
		return likeCount + dislikeCount;
	}

	EtfRatingCountRow plus(EtfRatingCountRow other) {
		return new EtfRatingCountRow(likeCount + other.likeCount, dislikeCount + other.dislikeCount);
	}
}
