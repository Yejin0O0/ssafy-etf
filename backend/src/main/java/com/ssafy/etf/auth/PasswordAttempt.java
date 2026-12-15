package com.ssafy.etf.auth;

/**
 * 로그인 잠금과 같이 세는 비밀번호 확인의 결과 (MVP-A02·A06). 부른 쪽이 자기 오류 코드로 바꾼다.
 */
public enum PasswordAttempt {
	/** 잠겨 있어 비밀번호를 비교하지 않았다 */
	LOCKED,
	/** 틀렸다. 실패 횟수를 늘렸고 5번째면 잠갔다 */
	MISMATCH,
	/** 맞았다. 실패 기록을 지웠다 */
	MATCHED
}
