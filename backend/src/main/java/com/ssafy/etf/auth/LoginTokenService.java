package com.ssafy.etf.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;

/**
 * 로그인 토큰 발급·재발급(Rotation)·확인과 로그인 묶음 종료 (ADR 0009, 인증 설계 02·03).
 */
@Service
public class LoginTokenService {

	static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(7);
	static final Duration REUSE_GRACE = Duration.ofSeconds(10);
	private static final int REFRESH_TOKEN_BYTES = 32;

	private final RefreshTokenStore store;
	private final AccessTokenProvider accessTokenProvider;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	public LoginTokenService(RefreshTokenStore store, AccessTokenProvider accessTokenProvider, Clock clock) {
		this.store = store;
		this.accessTokenProvider = accessTokenProvider;
		this.clock = clock;
	}

	/**
	 * 로그인 성공 뒤 부른다. 새 로그인 묶음을 만들고 그 묶음의 첫 토큰을 준다.
	 */
	@Transactional
	public LoginTokens issue(long memberId, MemberRole role) {
		Instant now = clock.instant();
		String familyId = UUID.randomUUID().toString();
		store.createFamily(familyId, memberId, now);
		return issueInFamily(memberId, role, familyId, now);
	}

	/**
	 * Refresh 토큰으로 새 Access·Refresh를 준다. 쓴 Refresh는 지우지 않고 사용 시각만 남긴다.
	 * 재사용을 감지해 묶음을 끝낸 것은 오류를 던져도 남겨야 하므로 롤백하지 않는다.
	 *
	 * @throws BusinessException {@code AUTH_REFRESH_INVALID}, {@code AUTH_REFRESH_RETRY}, {@code AUTH_REFRESH_REUSED}
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public LoginTokens refresh(String refreshToken) {
		if (refreshToken == null || refreshToken.isBlank()) {
			throw refreshError(AuthErrorCode.AUTH_REFRESH_INVALID, "Refresh 토큰이 없습니다.");
		}
		Instant now = clock.instant();
		StoredRefreshToken stored = store.findForUpdate(SecretHash.of(refreshToken))
			.orElseThrow(() -> refreshError(AuthErrorCode.AUTH_REFRESH_INVALID, "모르는 Refresh 토큰입니다."));
		if (stored.familyRevoked() || !now.isBefore(stored.expiresAt())) {
			throw refreshError(AuthErrorCode.AUTH_REFRESH_INVALID, "만료됐거나 끝난 로그인 묶음입니다.");
		}
		if (stored.usedAt() != null) {
			if (Duration.between(stored.usedAt(), now).compareTo(REUSE_GRACE) < 0) {
				throw refreshError(AuthErrorCode.AUTH_REFRESH_RETRY, "방금 쓴 Refresh 토큰입니다.");
			}
			store.revokeFamily(stored.familyId(), now);
			throw refreshError(AuthErrorCode.AUTH_REFRESH_REUSED, "이미 쓴 Refresh 토큰이 다시 왔습니다.");
		}
		store.markUsed(stored.id(), now);
		return issueInFamily(stored.memberId(), stored.role(), stored.familyId(), now);
	}

	/**
	 * Access 토큰의 서명·만료를 보고, 회원과 로그인 묶음이 아직 유효한지 DB로 확인한다.
	 *
	 * @throws BusinessException {@code AUTH_TOKEN_EXPIRED} 또는 {@code AUTH_TOKEN_INVALID}
	 */
	@Transactional(readOnly = true)
	public AuthenticatedMember authenticate(String accessToken) {
		AuthenticatedMember member = accessTokenProvider.parse(accessToken);
		if (!store.isFamilyActive(member.familyId(), member.memberId())) {
			throw new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "끝났거나 없는 로그인 묶음입니다.");
		}
		return member;
	}

	/**
	 * 로그아웃 (MVP-A02). Refresh 쿠키의 묶음과 Access의 묶음을 끝낸다. 둘 다 없거나 모르는 값이거나 이미 끝난 묶음이어도
	 * 예외 없이 끝난다(멱등). Refresh 행은 재발급과 겹치지 않게 잠그고 찾는다.
	 *
	 * @param refreshToken Refresh 쿠키 값. 없으면 {@code null}
	 * @param accessFamilyId 유효한 Access의 로그인 묶음. 없으면 {@code null}
	 */
	@Transactional
	public void logout(String refreshToken, String accessFamilyId) {
		Instant now = clock.instant();
		if (refreshToken != null && !refreshToken.isBlank()) {
			store.findForUpdate(SecretHash.of(refreshToken))
				.filter(stored -> now.isBefore(stored.expiresAt()))
				.ifPresent(stored -> store.revokeFamily(stored.familyId(), now));
		}
		if (accessFamilyId != null) {
			store.revokeFamily(accessFamilyId, now);
		}
	}

	/**
	 * 회원의 모든 로그인 묶음을 끝낸다. 비밀번호 재설정(MVP-A04)이 쓴다.
	 */
	@Transactional
	public void revokeAllFamilies(long memberId) {
		store.revokeAllFamilies(memberId, clock.instant());
	}

	/**
	 * 회원의 로그인 묶음과 Refresh 토큰을 지운다. 회원 탈퇴(MVP-A06)가 쓴다.
	 */
	@Transactional
	public void deleteAllFamilies(long memberId) {
		store.deleteAllFamilies(memberId);
	}

	/**
	 * 하루 한 번 정리 (인증 설계 03). 끝난 묶음은 기발급 Access 유효기간(30분)이 지나야 지운다.
	 */
	@Transactional
	public void cleanUp() {
		Instant now = clock.instant();
		store.cleanUp(now, now.minus(AccessTokenProvider.ACCESS_TOKEN_TTL));
	}

	private LoginTokens issueInFamily(long memberId, MemberRole role, String familyId, Instant now) {
		String refreshToken = newRefreshToken();
		store.save(memberId, familyId, SecretHash.of(refreshToken), now.plus(REFRESH_TOKEN_TTL), now);
		return new LoginTokens(accessTokenProvider.issue(memberId, role, familyId), refreshToken);
	}

	private String newRefreshToken() {
		byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static BusinessException refreshError(AuthErrorCode code, String detail) {
		return new BusinessException(code, detail);
	}
}
