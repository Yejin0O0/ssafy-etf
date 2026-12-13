package com.ssafy.etf.riskprofile;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 투자성향 테스트 도메인 오류 코드 (API 규약 7절 도메인 오류 코드).
 */
public enum RiskProfileErrorCode implements ErrorCode {
	/** 제출의 문항 버전이 지금 문항 버전과 다름 (MVP-T04 보충) */
	RISK_PROFILE_QUESTION_VERSION_CHANGED(HttpStatus.CONFLICT),
	/** 같은 시도 ID에 다른 답이 오거나 다른 제출자가 보냄 (MVP-T04 보충) */
	RISK_PROFILE_ATTEMPT_CONFLICT(HttpStatus.CONFLICT),
	/** 첫 제출 뒤 24시간이 지나 재전송으로 결과를 복구할 수 없음. 다시 테스트하도록 안내한다 (MVP-T04 보충) */
	RISK_PROFILE_ATTEMPT_EXPIRED(HttpStatus.GONE),
	/** 회원 계정에 저장된 테스트 결과가 없음. FE는 오류가 아닌 "테스트 결과 없음"으로 다룬다 (MVP-T06, MVP-T12) */
	RISK_PROFILE_RESULT_NOT_FOUND(HttpStatus.NOT_FOUND),
	/** 결과 이전 때 사용자가 확인한 뒤 계정 결과가 바뀜(생김·바뀜·없어짐). FE는 계정 결과를 다시 보여 주고 다시 묻는다 (MVP-T12 보충 3) */
	RISK_PROFILE_RESULT_VERSION_CHANGED(HttpStatus.CONFLICT),
	/**
	 * 이전할 수 없는 비회원 임시 결과: 없음, 만든 지 24시간 지남, 다른 계정이 이미 이전함. 확정 거부라 FE는 이전용 resultId를 지운다
	 * (MVP-T12 보충)
	 */
	RISK_PROFILE_GUEST_RESULT_UNAVAILABLE(HttpStatus.GONE);

	private final HttpStatus status;

	RiskProfileErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
