package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 소식 해설 상태를 메모리에 둔 가짜 Mapper. SQL은 {@code UpdateExplanationMapperTest}(DbTest)가 본다.
 */
class FakeUpdateExplanationMapper implements UpdateExplanationMapper {

	static final class Row {
		final long id;
		final UpdateSource source;
		final LocalDate publishedDate;
		final LocalDateTime createdAt;
		UpdateStatus status;
		int attemptCount;
		String lastError;
		String sourceText;
		String explanation;
		String promptVersion;
		String checkResult;
		LocalDateTime updatedAt;

		Row(long id, UpdateSource source, LocalDate publishedDate, LocalDateTime createdAt, UpdateStatus status,
			String sourceText) {
			this.id = id;
			this.source = source;
			this.publishedDate = publishedDate;
			this.createdAt = createdAt;
			this.status = status;
			this.sourceText = sourceText;
			this.updatedAt = createdAt;
		}
	}

	final Map<Long, Row> rows = new LinkedHashMap<>();

	Row add(UpdateSource source, LocalDate publishedDate, LocalDateTime createdAt, UpdateStatus status,
		String sourceText) {
		Row row = new Row(rows.size() + 1L, source, publishedDate, createdAt, status, sourceText);
		rows.put(row.id, row);
		return row;
	}

	@Override
	public int expireCollected(LocalDateTime collectedBefore, LocalDateTime now) {
		int count = 0;
		for (Row row : rows.values()) {
			if (row.status == UpdateStatus.COLLECTED && !row.createdAt.isAfter(collectedBefore)) {
				row.status = UpdateStatus.FALLBACK;
				row.lastError = UpdateCheck.EXPIRED.name();
				count++;
			}
		}
		return count;
	}

	@Override
	public List<UpdateExplainTarget> findCollected() {
		return sorted(rows.values().stream().filter(row -> row.status == UpdateStatus.COLLECTED).toList());
	}

	@Override
	public List<UpdateExplainTarget> findRegenerationTargets(UpdateRegeneration target, String promptVersion) {
		return rows.values().stream().filter(row -> switch (target) {
			case OLD_PROMPT_VERSION -> row.status == UpdateStatus.EXPLAINED && row.promptVersion != null
				&& !row.promptVersion.equals(promptVersion);
			case FALLBACK -> row.status == UpdateStatus.FALLBACK;
		}).sorted(Comparator.comparing((Row row) -> row.updatedAt).thenComparing(row -> row.id))
			.map(row -> new UpdateExplainTarget(row.id, row.attemptCount, row.sourceText)).toList();
	}

	private static List<UpdateExplainTarget> sorted(List<Row> rows) {
		return rows.stream().sorted(Comparator.comparing((Row row) -> row.publishedDate).reversed())
			.map(row -> new UpdateExplainTarget(row.id, row.attemptCount, row.sourceText)).toList();
	}

	@Override
	public void recordFailure(long id, String lastError, boolean fallback, LocalDateTime now) {
		Row row = rows.get(id);
		row.attemptCount++;
		row.lastError = lastError;
		row.updatedAt = now;
		if (fallback) {
			row.status = UpdateStatus.FALLBACK;
		}
	}

	@Override
	public void markFallback(long id, String lastError, LocalDateTime now) {
		rows.get(id).status = UpdateStatus.FALLBACK;
		rows.get(id).lastError = lastError;
		rows.get(id).updatedAt = now;
	}

	@Override
	public void resetAttempts(long id, LocalDateTime now) {
		rows.get(id).attemptCount = 0;
		rows.get(id).lastError = null;
		rows.get(id).updatedAt = now;
	}

	@Override
	public void upsertExplanation(long id, String content, String model, String promptVersion, String checkResult,
		LocalDateTime now) {
		Row row = rows.get(id);
		row.explanation = content;
		row.promptVersion = promptVersion;
		row.checkResult = checkResult;
	}

	@Override
	public void markExplained(long id, LocalDateTime now) {
		rows.get(id).status = UpdateStatus.EXPLAINED;
		rows.get(id).lastError = null;
		rows.get(id).updatedAt = now;
	}

	@Override
	public int deleteSourceTextsPublishedOnOrBefore(LocalDate date) {
		throw new UnsupportedOperationException("보관 정리는 DbTest가 본다");
	}

	@Override
	public int deleteExplanationsPublishedOnOrBefore(LocalDate date) {
		throw new UnsupportedOperationException("보관 정리는 DbTest가 본다");
	}
}
