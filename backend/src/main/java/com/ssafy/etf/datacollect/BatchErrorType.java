package com.ssafy.etf.datacollect;

/**
 * 실패 유형. data-pipeline.md 재시도 표의 ①~⑤에 하나씩 대응한다.
 */
public enum BatchErrorType {
	/** ① 일시적 호출 실패: 네트워크 오류, 타임아웃, 5xx, 429 */
	TRANSIENT_CALL,
	/** ② 데이터 미반영: 거래일인데 0건, 기준일이 목표 거래일 이전. 임베딩 작업에서는 상장 ETF의 입력 누락 */
	NOT_REFLECTED,
	/** ③ 인증·요청 오류: 401·403, 400 */
	AUTH_REQUEST,
	/** ④ 검증 실패: 건수 급감, 종가 0 다수, 응답 종목코드 불일치. 임베딩 작업에서는 임베딩 생성 불가(재시도하지 않는 확인용 기록) */
	VALIDATION,
	/** ⑤ 부분 실패: ETFro 실패 종목이 대상의 1% 초과 */
	PARTIAL_FAILURE
}
