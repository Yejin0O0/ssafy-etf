package com.ssafy.etf.auth;

import java.time.Instant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code login_failure} 테이블. SQL은 {@code mapper/LoginFailureMapper.xml}에 있다. {@code email}은 정규화한 값이다.
 */
@Mapper
public interface LoginFailureMapper {

	/** 행이 없으면 실패 0번으로 만든다. 같은 이메일의 로그인을 행 잠금으로 줄 세우기 위해서다 */
	void insertIfAbsent(
		@Param("email")
		String email,
		@Param("now")
		Instant now);

	/** 트랜잭션이 끝날 때까지 행을 잠근다 */
	LoginFailure findForUpdate(String email);

	void updateFailure(
		@Param("email")
		String email,
		@Param("failCount")
		int failCount,
		@Param("lockedUntil")
		Instant lockedUntil,
		@Param("failedAt")
		Instant failedAt);

	void delete(String email);

	/** 마지막 실패가 {@code before} 이전인 행을 지운다 */
	int deleteFailedBefore(Instant before);
}
