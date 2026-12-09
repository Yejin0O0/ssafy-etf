package com.ssafy.etf.auth;

import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Optional;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * 브라우저에 잠깐 맡기는 값을 JWT 서명 키로 서명한다 (인증 설계 04). 서명만 하고 암호화하지 않는다.
 * 용도({@code use})가 다른 토큰은 받지 않는다. Access 토큰은 용도가 없어 여기서 통하지 않는다.
 */
class SignedCookieToken {

	private static final String USE_CLAIM = "use";

	private final MACSigner signer;
	private final MACVerifier verifier;
	private final Clock clock;

	SignedCookieToken(JwtProperties properties, Clock clock) {
		try {
			this.signer = new MACSigner(properties.secretBytes());
			this.verifier = new MACVerifier(properties.secretBytes());
		} catch (JOSEException ex) {
			throw new IllegalArgumentException("JWT 서명 키를 쓸 수 없습니다.", ex);
		}
		this.clock = clock;
	}

	String issue(String use, Map<String, String> claims, Duration ttl) {
		Instant now = clock.instant();
		JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
			.claim(USE_CLAIM, use)
			.expirationTime(Date.from(now.plus(ttl)));
		claims.forEach(builder::claim);
		SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), builder.build());
		try {
			jwt.sign(signer);
		} catch (JOSEException ex) {
			throw new IllegalStateException("쿠키 값에 서명하지 못했습니다.", ex);
		}
		return jwt.serialize();
	}

	/** 서명·만료·용도가 모두 맞을 때만 내용을 준다. */
	Optional<JWTClaimsSet> verify(String token, String use) {
		if (token == null || token.isBlank()) {
			return Optional.empty();
		}
		try {
			SignedJWT jwt = SignedJWT.parse(token);
			if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
				return Optional.empty();
			}
			JWTClaimsSet claims = jwt.getJWTClaimsSet();
			Date expiresAt = claims.getExpirationTime();
			boolean alive = expiresAt != null && clock.instant().isBefore(expiresAt.toInstant());
			return alive && use.equals(claims.getStringClaim(USE_CLAIM)) ? Optional.of(claims) : Optional.empty();
		} catch (ParseException | JOSEException ex) {
			return Optional.empty();
		}
	}
}
