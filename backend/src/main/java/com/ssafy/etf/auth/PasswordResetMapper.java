package com.ssafy.etf.auth;

import java.time.Instant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code password_reset_token} 테이블과 재설정에 쓰는 이메일 계정. SQL은 {@code mapper/PasswordResetMapper.xml}에 있다.
 */
@Mapper
public interface PasswordResetMapper {

	/**
	 * 이메일 계정의 회원 ID. 트랜잭션이 끝날 때까지 계정 행을 잠가 같은 회원의 요청을 줄 세운다.
	 * 이메일 계정이 없으면(가입하지 않았거나 카카오 회원) {@code null}
	 */
	Long findLocalAccountMemberIdForUpdate(String email);

	/** 그 회원의 가장 최근 요청 시각. 없으면 {@code null} */
	Instant findLatestCreatedAt(long memberId);

	/** 새 링크 메일 발송에 성공하면 그 회원의 이 링크보다 먼저 만든 링크를 지운다. 이전 링크가 무효가 된다 */
	void deleteOthersCreatedBefore(
		@Param("memberId")
		long memberId,
		@Param("tokenHash")
		String tokenHash,
		@Param("createdAt")
		Instant createdAt);

	/** 메일을 보내지 못한 링크 하나만 지운다 */
	void deleteByTokenHash(String tokenHash);

	void insert(
		@Param("memberId")
		long memberId,
		@Param("tokenHash")
		String tokenHash,
		@Param("expiresAt")
		Instant expiresAt,
		@Param("createdAt")
		Instant createdAt);

	/** 계정 잠금을 얻기 위한 소유자 조회. 사용 가능 여부는 잠금 조회로 다시 확인한다 */
	PasswordResetToken findByTokenHash(String tokenHash);

	/** 트랜잭션이 끝날 때까지 증표 행을 잠근다. 없거나 이메일 계정이 없으면 {@code null} */
	PasswordResetToken findByTokenHashForUpdate(String tokenHash);

	void invalidateIssuedTokens(
		@Param("memberId")
		long memberId,
		@Param("usedAt")
		Instant usedAt);

	void updatePassword(
		@Param("memberId")
		long memberId,
		@Param("passwordHash")
		String passwordHash);

	/** 정리 작업. 이 시각보다 먼저 만료된 행을 지운다 */
	void deleteExpiredBefore(Instant expiredBefore);
}
