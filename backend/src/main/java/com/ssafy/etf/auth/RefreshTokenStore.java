package com.ssafy.etf.auth;

import java.time.Instant;
import java.util.Optional;

/**
 * 로그인 묶음과 Refresh 토큰 저장소 (인증 설계 07). 지금은 MyBatis 구현만 있다.
 * Redis로 바꾸면 Refresh 행 저장과 만료 정리만 바뀌고, 로그인 묶음 상태는 MySQL에 남는다.
 */
public interface RefreshTokenStore {

	void createFamily(String familyId, long memberId, Instant now);

	void save(long memberId, String familyId, String tokenHash, Instant expiresAt, Instant now);

	/** 같은 토큰의 동시 재발급을 줄 세우려고 행을 잠근다. 트랜잭션 안에서 부른다 */
	Optional<StoredRefreshToken> findForUpdate(String tokenHash);

	void markUsed(long tokenId, Instant now);

	/** 회원이 있고, 묶음이 그 회원의 것이며, 끝나지 않았으면 {@code true} */
	boolean isFamilyActive(String familyId, long memberId);

	void revokeFamily(String familyId, Instant now);

	void revokeAllFamilies(long memberId, Instant now);

	void deleteAllFamilies(long memberId);

	/**
	 * 만료된 Refresh 행, {@code revokedBefore} 전에 끝난 묶음, Refresh가 남지 않은 활성 묶음을 지운다 (인증 설계 03).
	 */
	void cleanUp(Instant now, Instant revokedBefore);
}
