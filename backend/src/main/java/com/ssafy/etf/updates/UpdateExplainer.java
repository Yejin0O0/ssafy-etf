package com.ssafy.etf.updates;

/**
 * 소식 해설 LLM (ADR 0038). 운영은 GMS를 부르고, 테스트는 가짜 응답으로 대신한다.
 * 호출할 수 없으면(키·주소 없음, 인증·한도·크레딧 오류, 네트워크 오류) {@link UpdateExplainerUnavailableException}을 던진다. 이 경우는 시도로
 * 세지 않는다. 이 소식의 요청만 거절되면(HTTP 400) {@link UpdateExplainerRejectedException}이고, 시도 실패로 센다.
 */
public interface UpdateExplainer {

	/**
	 * @param llmInput 표를 '항목: 값' 줄로 바꾼 원문 발췌
	 * @return LLM이 낸 JSON 글. 스키마는 검사가 본다
	 */
	String explain(String llmInput, UpdateExplanationRules rules);

	/** 검사용 LLM (UPD-06 보충 6). 응답을 읽지 못하면 실패 판정으로 돌려준다 */
	ReviewVerdict review(UpdateExplanation explanation, UpdateExplanationRules rules);

	/**
	 * @param forbiddenExpression 금지 표현 묶음에 해당하는 표현이 있다
	 * @param numberMismatch 숫자가 근거와 다른 대상(지표·기간·회사)에 붙었다
	 */
	record ReviewVerdict(boolean forbiddenExpression, boolean numberMismatch) {

		public static final ReviewVerdict UNREADABLE = new ReviewVerdict(true, true);

		public boolean passed() {
			return !forbiddenExpression && !numberMismatch;
		}
	}
}
