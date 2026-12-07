package com.ssafy.etf.auth;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Repository;

/**
 * {@link RefreshTokenStore}의 MySQL 구현.
 */
@Repository
public class MyBatisRefreshTokenStore implements RefreshTokenStore {

	private final LoginTokenMapper mapper;

	public MyBatisRefreshTokenStore(LoginTokenMapper mapper) {
		this.mapper = mapper;
	}

	@Override
	public void createFamily(String familyId, long memberId, Instant now) {
		mapper.insertLoginSession(familyId, memberId, now);
	}

	@Override
	public void save(long memberId, String familyId, String tokenHash, Instant expiresAt, Instant now) {
		mapper.insertRefreshToken(memberId, familyId, tokenHash, expiresAt, now);
	}

	@Override
	public Optional<StoredRefreshToken> findForUpdate(String tokenHash) {
		return mapper.findRefreshTokenForUpdate(tokenHash);
	}

	@Override
	public void markUsed(long tokenId, Instant now) {
		mapper.markRefreshTokenUsed(tokenId, now);
	}

	@Override
	public boolean isFamilyActive(String familyId, long memberId) {
		return mapper.existsActiveFamily(familyId, memberId);
	}

	@Override
	public void revokeFamily(String familyId, Instant now) {
		mapper.revokeFamily(familyId, now);
	}

	@Override
	public void revokeAllFamilies(long memberId, Instant now) {
		mapper.revokeAllFamilies(memberId, now);
	}

	@Override
	public void deleteAllFamilies(long memberId) {
		mapper.deleteRefreshTokensOfMember(memberId);
		mapper.deleteFamiliesOfMember(memberId);
	}

	@Override
	public void cleanUp(Instant now, Instant revokedBefore) {
		mapper.deleteExpiredRefreshTokens(now);
		mapper.deleteFamiliesRevokedBefore(revokedBefore);
		mapper.deleteActiveFamiliesWithoutRefreshTokens();
	}
}
