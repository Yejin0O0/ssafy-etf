package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 소식 해설 배치와 보관 정리. SQL은 {@code UpdateExplanationMapper.xml}에 있다.
 */
@Mapper
public interface UpdateExplanationMapper {

	/** 그 시각 이전에 수집했는데 아직 {@code COLLECTED}인 소식을 {@code FALLBACK}으로 바꾼다 */
	int expireCollected(
		@Param("collectedBefore")
		LocalDateTime collectedBefore,
		@Param("now")
		LocalDateTime now);

	/** {@code COLLECTED} 소식. 발표일이 늦은 순 */
	List<UpdateExplainTarget> findCollected();

	/** 다시 만들기 대상. 발표일이 늦은 순 */
	List<UpdateExplainTarget> findRegenerationTargets(
		@Param("target")
		UpdateRegeneration target,
		@Param("promptVersion")
		String promptVersion);

	/** 시도 횟수를 올리고 실패한 검사 이름을 남긴다. {@code fallback}이면 {@code FALLBACK}으로 바꾼다 */
	void recordFailure(
		@Param("id")
		long id,
		@Param("lastError")
		String lastError,
		@Param("fallback")
		boolean fallback,
		@Param("now")
		LocalDateTime now);

	/** 시도 없이 {@code FALLBACK}으로 바꾼다 */
	void markFallback(
		@Param("id")
		long id,
		@Param("lastError")
		String lastError,
		@Param("now")
		LocalDateTime now);

	/** 다시 만들기: 시도 횟수를 0부터 센다 */
	void resetAttempts(
		@Param("id")
		long id,
		@Param("now")
		LocalDateTime now);

	/** 해설을 쓰거나 덮어쓴다 */
	void upsertExplanation(
		@Param("id")
		long id,
		@Param("content")
		String content,
		@Param("model")
		String model,
		@Param("promptVersion")
		String promptVersion,
		@Param("checkResult")
		String checkResult,
		@Param("now")
		LocalDateTime now);

	void markExplained(
		@Param("id")
		long id,
		@Param("now")
		LocalDateTime now);

	void deleteExplanation(
		@Param("id")
		long id);

	/** 발표일이 그날 이전(그날 포함)인 소식의 원문 발췌를 지운다 */
	int deleteSourceTextsPublishedOnOrBefore(
		@Param("date")
		LocalDate date);

	/** 발표일이 그날 이전(그날 포함)인 소식의 해설을 지운다 */
	int deleteExplanationsPublishedOnOrBefore(
		@Param("date")
		LocalDate date);
}
