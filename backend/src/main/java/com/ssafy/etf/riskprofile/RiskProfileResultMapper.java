package com.ssafy.etf.riskprofile;

import java.time.LocalDateTime;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 투자성향 테스트 결과·응답 로그 테이블. SQL은 {@code mapper/RiskProfileResultMapper.xml}에 있다.
 */
@Mapper
public interface RiskProfileResultMapper {

	Optional<RiskProfileResponseLogRow> findLog(String attemptId);

	/** 잠금 읽기라 다른 트랜잭션이 방금 커밋한 행도 본다 */
	Optional<RiskProfileResponseLogRow> findLogForShare(String attemptId);

	/** 같은 시도 ID가 있으면 {@code DuplicateKeyException} */
	void insertLog(
		@Param("attemptId")
		String attemptId,
		@Param("memberId")
		Long memberId,
		@Param("resultId")
		String resultId,
		@Param("answers")
		String answers,
		@Param("score")
		RiskProfileScore score,
		@Param("questionVersion")
		int questionVersion,
		@Param("entryPath")
		String entryPath,
		@Param("channel")
		String channel,
		@Param("createdAt")
		LocalDateTime createdAt);

	void insertGuestResult(
		@Param("resultId")
		String resultId,
		@Param("score")
		RiskProfileScore score,
		@Param("answers")
		String answers,
		@Param("questionVersion")
		int questionVersion,
		@Param("completedAt")
		LocalDateTime completedAt);

	Optional<RiskProfileMemberResultRow> findMemberResult(long memberId);

	boolean existsMember(long memberId);

	/** 회원 행을 공유 잠금으로 읽는다. 트랜잭션이 끝날 때까지 탈퇴(삭제)를 막는다 */
	boolean lockMember(long memberId);

	/** 회원 결과를 넣거나 덮어쓰고 version을 올린다 */
	void upsertMemberResult(
		@Param("memberId")
		long memberId,
		@Param("score")
		RiskProfileScore score,
		@Param("answers")
		String answers,
		@Param("questionVersion")
		int questionVersion,
		@Param("completedAt")
		LocalDateTime completedAt);

	/**
	 * 이전하지 않았고 기준 시각까지 만든 임시 결과를 {@code limit}건까지 지운다.
	 *
	 * @return 지운 행 수
	 */
	int deleteUnclaimedGuestResultsBefore(
		@Param("cutoff")
		LocalDateTime cutoff,
		@Param("limit")
		int limit);

	/**
	 * 기준 시각까지 이전한 임시 결과를 {@code limit}건까지 지운다.
	 *
	 * @return 지운 행 수
	 */
	int deleteClaimedGuestResultsBefore(
		@Param("cutoff")
		LocalDateTime cutoff,
		@Param("limit")
		int limit);

	/** 이전할 임시 결과를 잠그고 읽는다. 같은 resultId의 이전 요청이 차례로 처리된다 */
	Optional<RiskProfileGuestResultRow> findGuestResultForUpdate(String resultId);

	/**
	 * 계정 결과가 없을 때 임시 결과로 계정 결과(version 1)를 만든다. 그사이 생겼으면 {@code DuplicateKeyException}
	 */
	void insertMemberResultFromGuest(
		@Param("memberId")
		long memberId,
		@Param("resultId")
		String resultId);

	/**
	 * 계정 결과가 {@code expectedVersion}일 때만 임시 결과로 덮어쓰고 version을 올린다.
	 *
	 * @return 바꾼 행 수. 그사이 버전이 바뀌었거나 결과가 없으면 0
	 */
	int overwriteMemberResultFromGuest(
		@Param("memberId")
		long memberId,
		@Param("resultId")
		String resultId,
		@Param("expectedVersion")
		long expectedVersion);

	void markGuestResultClaimed(
		@Param("resultId")
		String resultId,
		@Param("memberId")
		long memberId,
		@Param("claimedAt")
		LocalDateTime claimedAt);
}
