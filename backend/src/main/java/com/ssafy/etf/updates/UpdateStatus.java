package com.ssafy.etf.updates;

/**
 * 소식 상태({@code update_item.status}, ERD 9절). 화면과 API는 {@code EXPLAINED}·{@code FALLBACK}만 읽는다.
 */
public enum UpdateStatus {
	/** 해설 대기 */
	COLLECTED,
	EXPLAINED,
	/** 해설 실패, 기본 문구 */
	FALLBACK,
	HIDDEN,
	/** 수집했을 때 이미 발표일이 7일을 넘어 해설하지 않는다. 정정 공시가 원 공시를 찾을 수 있게 남긴다 */
	SKIPPED
}
