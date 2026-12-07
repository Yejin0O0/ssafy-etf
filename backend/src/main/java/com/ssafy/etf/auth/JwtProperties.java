package com.ssafy.etf.auth;

import java.nio.charset.StandardCharsets;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Access 토큰 서명 설정. 키는 환경변수 {@code JWT_SECRET}으로만 넣는다 (인증 설계 06 비밀 값 관리).
 *
 * @param secret HS256 서명 키. UTF-8로 32바이트 이상
 */
@ConfigurationProperties("auth.jwt")
public record JwtProperties(String secret) {

	static final int MIN_SECRET_BYTES = 32;

	public JwtProperties {
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
			throw new IllegalArgumentException("auth.jwt.secret(JWT_SECRET)은 32바이트 이상이어야 합니다.");
		}
	}

	byte[] secretBytes() {
		return secret.getBytes(StandardCharsets.UTF_8);
	}

	@Override
	public String toString() {
		return "JwtProperties[secret=***]";
	}
}
