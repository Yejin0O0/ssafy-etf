package com.ssafy.etf.auth;

import java.time.Instant;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code login_session}, {@code refresh_token} 테이블. SQL은 {@code mapper/LoginTokenMapper.xml}에 있다.
 */
@Mapper
public interface LoginTokenMapper {

	void insertLoginSession(
		@Param("familyId")
		String familyId,
		@Param("memberId")
		long memberId,
		@Param("createdAt")
		Instant createdAt);

	void insertRefreshToken(
		@Param("memberId")
		long memberId,
		@Param("familyId")
		String familyId,
		@Param("tokenHash")
		String tokenHash,
		@Param("expiresAt")
		Instant expiresAt,
		@Param("createdAt")
		Instant createdAt);

	Optional<StoredRefreshToken> findRefreshTokenForUpdate(String tokenHash);

	void markRefreshTokenUsed(
		@Param("id")
		long id,
		@Param("usedAt")
		Instant usedAt);

	boolean existsActiveFamily(
		@Param("familyId")
		String familyId,
		@Param("memberId")
		long memberId);

	void revokeFamily(
		@Param("familyId")
		String familyId,
		@Param("revokedAt")
		Instant revokedAt);

	void revokeAllFamilies(
		@Param("memberId")
		long memberId,
		@Param("revokedAt")
		Instant revokedAt);

	void deleteRefreshTokensOfMember(long memberId);

	void deleteFamiliesOfMember(long memberId);

	void deleteExpiredRefreshTokens(Instant now);

	void deleteFamiliesRevokedBefore(Instant revokedBefore);

	void deleteActiveFamiliesWithoutRefreshTokens();

	int countFamiliesOf(long memberId);
}
