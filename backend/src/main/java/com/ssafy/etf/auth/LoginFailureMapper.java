package com.ssafy.etf.auth;

import java.time.Instant;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * {@code login_failure} 테이블. SQL은 {@code mapper/LoginFailureMapper.xml}에 있다. {@code email}은 정규화한 값이다.
 */
@Mapper
public interface LoginFailureMapper {

	Optional<Instant> findLockedUntil(String email);

	/**
	 * 실패를 하나 센다. 잠금이 풀린 행은 1부터 다시 세고, {@code maxFailures}번째 실패에서 {@code lockedUntil}까지 잠근다.
	 */
	void recordFailure(
		@Param("email")
		String email,
		@Param("failedAt")
		Instant failedAt,
		@Param("maxFailures")
		int maxFailures,
		@Param("lockedUntil")
		Instant lockedUntil);

	void delete(String email);

	/** 마지막 실패가 {@code before} 이전인 행을 지운다 */
	int deleteFailedBefore(Instant before);
}
