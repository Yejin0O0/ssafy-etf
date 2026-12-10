package com.ssafy.etf.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 비밀번호 재설정 메일의 링크 설정 (MVP-A04).
 *
 * @param linkBaseUrl 브라우저가 여는 FE 주소. 링크는 이 주소 뒤에 {@code /password/reset?token=…}을 붙인다
 */
@ConfigurationProperties("auth.password-reset")
public record PasswordResetProperties(@DefaultValue("http://localhost:5173") String linkBaseUrl) {

	/** 증표를 담은 재설정 화면 주소 */
	String linkFor(String token) {
		return linkBaseUrl + "/password/reset?token=" + token;
	}
}
