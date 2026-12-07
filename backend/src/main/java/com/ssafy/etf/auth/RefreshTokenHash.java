package com.ssafy.etf.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Refresh 토큰은 원문 대신 SHA-256 해시(hex 64자)로 저장하고 찾는다 (인증 설계 02).
 */
final class RefreshTokenHash {

	private RefreshTokenHash() {
		// 인스턴스를 만들지 않는다
	}

	static String of(String refreshToken) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
				.digest(refreshToken.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256을 쓸 수 없습니다.", ex);
		}
	}
}
