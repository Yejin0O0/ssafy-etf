package com.ssafy.etf.auth;

import java.time.Instant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code email_verification} 테이블. SQL은 {@code mapper/EmailVerificationMapper.xml}에 있다. {@code email}은 정규화한 값이다.
 */
@Mapper
public interface EmailVerificationMapper {

	/**
	 * 행이 없으면 바로 다시 보낼 수 있고 쓸 수 없는 빈 코드로 만든다. 같은 이메일의 발송을 행 잠금으로 줄 세우기 위해서다.
	 * 발송이 실패하면 트랜잭션과 함께 사라진다
	 */
	void insertIfAbsent(String email);

	/** 트랜잭션이 끝날 때까지 행을 잠근다. 없으면 {@code null} */
	EmailVerification findForUpdate(String email);

	/** 새 코드로 덮어쓴다. 틀린 횟수, 확인 시각, 증표를 모두 비운다 */
	void overwriteCode(
		@Param("email")
		String email,
		@Param("codeHash")
		String codeHash,
		@Param("sentAt")
		Instant sentAt,
		@Param("expiresAt")
		Instant expiresAt);

	void updateFailCount(
		@Param("email")
		String email,
		@Param("failCount")
		int failCount);

	void markVerified(
		@Param("email")
		String email,
		@Param("verifiedAt")
		Instant verifiedAt,
		@Param("proofHash")
		String proofHash,
		@Param("proofExpiresAt")
		Instant proofExpiresAt);

	/** 증표 해시로 이메일을 찾고 트랜잭션이 끝날 때까지 행을 잠근다. 없으면 {@code null} */
	String findEmailByProofHashForUpdate(String proofHash);

	void markProofUsed(
		@Param("email")
		String email,
		@Param("usedAt")
		Instant usedAt);

	/** 코드와 증표가 모두 {@code before} 이전에 만료된 행을 지운다 */
	int deleteExpiredBefore(Instant before);
}
