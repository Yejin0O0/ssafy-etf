package com.ssafy.etf.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Refresh 토큰, 이메일 인증 코드, 인증 증표는 원문 대신 SHA-256 해시(hex 64자)로 저장하고 찾는다 (인증 설계 02, ERD 2).
 */
final class SecretHash {

	private SecretHash() {
		// 인스턴스를 만들지 않는다
	}

	static String of(String secret) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
				.digest(secret.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256을 쓸 수 없습니다.", ex);
		}
	}
}
