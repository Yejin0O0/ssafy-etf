package com.ssafy.etf.auth;

import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import org.springframework.stereotype.Component;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;

/**
 * Access 토큰(JWT, HS256)을 만들고 서명·만료를 확인한다 (인증 설계 02).
 * 회원과 로그인 묶음이 아직 유효한지는 {@link LoginTokenService#authenticate}가 DB로 확인한다.
 */
@Component
public class AccessTokenProvider {

	static final Duration ACCESS_TOKEN_TTL = Duration.ofMinutes(30);
	private static final String ROLE_CLAIM = "role";
	private static final String FAMILY_CLAIM = "fid";

	private final MACSigner signer;
	private final MACVerifier verifier;
	private final Clock clock;

	public AccessTokenProvider(JwtProperties properties, Clock clock) {
		try {
			this.signer = new MACSigner(properties.secretBytes());
			this.verifier = new MACVerifier(properties.secretBytes());
		} catch (JOSEException ex) {
			throw new IllegalArgumentException("JWT 서명 키를 쓸 수 없습니다.", ex);
		}
		this.clock = clock;
	}

	public String issue(long memberId, MemberRole role, String familyId) {
		Instant now = clock.instant();
		JWTClaimsSet claims = new JWTClaimsSet.Builder()
			.subject(String.valueOf(memberId))
			.claim(ROLE_CLAIM, role.name())
			.claim(FAMILY_CLAIM, familyId)
			.issueTime(Date.from(now))
			.expirationTime(Date.from(now.plus(ACCESS_TOKEN_TTL)))
			.build();
		SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
		try {
			jwt.sign(signer);
		} catch (JOSEException ex) {
			throw new IllegalStateException("Access 토큰에 서명하지 못했습니다.", ex);
		}
		return jwt.serialize();
	}

	/**
	 * 서명을 먼저 확인하고 만료를 본다. 위조된 토큰은 만료됐어도 {@code AUTH_TOKEN_INVALID}다.
	 *
	 * @throws BusinessException {@code AUTH_TOKEN_EXPIRED} 또는 {@code AUTH_TOKEN_INVALID}
	 */
	public AuthenticatedMember parse(String token) {
		JWTClaimsSet claims = verifiedClaims(token);
		Date expiresAt = claims.getExpirationTime();
		if (expiresAt == null) {
			throw invalid("만료 시각이 없습니다.");
		}
		if (!clock.instant().isBefore(expiresAt.toInstant())) {
			throw new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "Access 토큰이 만료됐습니다.");
		}
		try {
			long memberId = Long.parseLong(claims.getSubject());
			MemberRole role = MemberRole.valueOf(claims.getStringClaim(ROLE_CLAIM));
			String familyId = claims.getStringClaim(FAMILY_CLAIM);
			if (familyId == null) {
				throw invalid("로그인 묶음이 없습니다.");
			}
			return new AuthenticatedMember(memberId, role, familyId);
		} catch (ParseException | IllegalArgumentException | NullPointerException ex) {
			throw invalid("클레임 형식이 올바르지 않습니다.");
		}
	}

	private JWTClaimsSet verifiedClaims(String token) {
		try {
			SignedJWT jwt = SignedJWT.parse(token);
			if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
				throw invalid("서명이 올바르지 않습니다.");
			}
			return jwt.getJWTClaimsSet();
		} catch (ParseException | JOSEException ex) {
			throw invalid("형식이 올바르지 않습니다.");
		}
	}

	private static BusinessException invalid(String detail) {
		return new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "Access 토큰: " + detail);
	}
}
