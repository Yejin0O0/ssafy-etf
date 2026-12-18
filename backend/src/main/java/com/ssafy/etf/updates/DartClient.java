package com.ssafy.etf.updates;

/**
 * Open DART를 한 번 부르고 응답 본문을 그대로 돌려준다. 해석은 {@link DartResponses}, 재시도와 호출 간격은 {@link UpdateCaller}가 맡는다.
 * HTTP 호출 실패는 {@link UpdateCallException}으로 던진다.
 */
public interface DartClient {

	/** 고유번호 목록({@code corpCode.xml}). Zip이거나 오류 XML이다 */
	byte[] corpCodes();

	/** 공시검색({@code list.json}) */
	String list(DartListQuery query);

	/** 공시서류원본파일({@code document.xml}). Zip이거나 오류 XML이다 */
	byte[] document(String receiptNo);
}
