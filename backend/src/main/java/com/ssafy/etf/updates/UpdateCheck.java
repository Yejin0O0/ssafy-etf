package com.ssafy.etf.updates;

/**
 * 소식 해설 검사와 기본 문구로 둔 이유 (UPD-06 보충 '검사'). 이름을 {@code update_item.last_error}와 검사 결과에 그대로 남긴다.
 */
public enum UpdateCheck {
	/** 1. 정한 JSON 스키마를 벗어났다 */
	SCHEMA,
	/** 2. 근거문장이 원문 발췌에 없거나 {@code ...}로 이었다. 항목만 버리고, 남은 항목이 없으면 시도 실패다 */
	EVIDENCE,
	/** 3. 숫자·날짜가 근거문장에 같은 표기로 없다. 항목은 버리고, 한줄요약이면 시도 실패다 */
	NUMBER,
	/** 4. 금지 표현 */
	FORBIDDEN,
	/** 5. 영문 문장이 섞였다 */
	LANGUAGE,
	/** 6. 검사용 LLM이 금지 표현이나 숫자 대상 불일치가 있다고 답했다 */
	REVIEW,
	/** GMS가 이 소식의 요청을 거절했다(HTTP 400: 입력 길이, 내용 필터 등). 다른 소식은 이어서 시도한다 */
	REJECTED,
	/** 원문 발췌가 없어 LLM을 부르지 않고 기본 문구로 둔다 */
	NO_SOURCE_TEXT,
	/** 수집하고 24시간이 지나도 해설하지 못했다 */
	EXPIRED
}
