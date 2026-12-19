package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 소식 해설 배치와 보관 정리 SQL (ERD 9절, Issue #348). 기업·공시·해설은 가짜 값이다. 개발 DB(TEST_DB=local)의 다른 행에 기대지 않게
 * 이 테스트가 넣은 소식만 본다.
 */
@DbTest
class UpdateExplanationMapperTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2097, 1, 5, 0, 0);
	private static final LocalDate DAY = LocalDate.of(2097, 1, 5);
	private static final String CONTENT = "{\"summary\":\"요약이에요.\",\"items\":[],\"terms\":[]}";

	@Autowired
	private UpdateExplanationMapper mapper;
	@Autowired
	private UpdateItemMapper itemMapper;
	@Autowired
	private UpdateCompanyMapper companyMapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;
	private long companyId;
	private int sequence;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		companyMapper.upsertAll(List.of(new UpdateCompanyEntry(CompanyMarket.KR, "900000", "99000001", null, "가")),
			NOW);
		companyId = companyMapper.findByMarket(CompanyMarket.KR).stream()
			.filter(company -> "99000001".equals(company.corpCode())).findFirst().orElseThrow().id();
	}

	@Test
	@DisplayName("COLLECTED 소식을 발표일이 늦은 순으로 원문 발췌와 함께 고르고, 발췌가 없으면 null이다")
	void findsCollectedLatestFirst() {
		long older = item(DAY.minusDays(1), UpdateStatus.COLLECTED, NOW);
		long newer = item(DAY, UpdateStatus.COLLECTED, NOW);
		long noText = item(DAY.minusDays(2), UpdateStatus.COLLECTED, NOW);
		long explained = item(DAY, UpdateStatus.EXPLAINED, NOW);
		itemMapper.insertSourceText(older, "원문 가", "a".repeat(64), NOW);
		itemMapper.insertSourceText(newer, "원문 나", "b".repeat(64), NOW);

		assertThat(mine(mapper.findCollected(), older, newer, noText, explained)).containsExactly(
			new UpdateExplainTarget(newer, 0, "원문 나"), new UpdateExplainTarget(older, 0, "원문 가"),
			new UpdateExplainTarget(noText, 0, null));
	}

	@Test
	@DisplayName("수집하고 24시간이 지난 COLLECTED 소식만 FALLBACK으로 바꾼다")
	void expiresCollected() {
		long old = item(DAY, UpdateStatus.COLLECTED, NOW.minusHours(24));
		long fresh = item(DAY, UpdateStatus.COLLECTED, NOW.minusHours(23));

		mapper.expireCollected(NOW.minusHours(24), NOW);

		assertThat(status(old)).containsEntry("status", "FALLBACK").containsEntry("last_error", "EXPIRED");
		assertThat(status(fresh)).containsEntry("status", "COLLECTED");
	}

	@Test
	@DisplayName("해설을 쓰면 EXPLAINED가 되고, 다시 쓰면 덮어쓴다. 실패는 시도 횟수를 올리고 검사 이름을 남긴다")
	void writesExplanationAndFailure() {
		long id = item(DAY, UpdateStatus.COLLECTED, NOW);
		mapper.recordFailure(id, "FORBIDDEN", false, NOW);
		mapper.recordFailure(id, "NUMBER", false, NOW);
		assertThat(status(id)).containsEntry("attempt_count", 2).containsEntry("last_error", "NUMBER");

		mapper.upsertExplanation(id, CONTENT, "m", "v1", "{\"droppedItemCount\":0}", NOW);
		mapper.upsertExplanation(id, CONTENT, "m", "v2", "{\"droppedItemCount\":1}", NOW);
		mapper.markExplained(id, NOW);

		assertThat(status(id)).containsEntry("status", "EXPLAINED").containsEntry("last_error", null);
		assertThat(jdbc.queryForObject("SELECT prompt_version FROM update_explanation WHERE update_item_id = ?",
			String.class, id)).isEqualTo("v2");

		mapper.resetAttempts(id, NOW);
		mapper.recordFailure(id, "REVIEW", true, NOW);
		assertThat(status(id)).containsEntry("status", "FALLBACK").containsEntry("attempt_count", 1);
	}

	@Test
	@DisplayName("해설 중에 숨긴 소식은 해설 저장·실패 기록이 상태를 바꾸지 않는다")
	void keepsHiddenStatus() {
		long id = item(DAY, UpdateStatus.HIDDEN, NOW);

		mapper.markExplained(id, NOW);
		mapper.recordFailure(id, "FORBIDDEN", true, NOW);
		mapper.markFallback(id, "NO_SOURCE_TEXT", NOW);
		mapper.resetAttempts(id, NOW);

		assertThat(status(id)).containsEntry("status", "HIDDEN").containsEntry("attempt_count", 0);
	}

	@Test
	@DisplayName("다시 만들기 대상은 옛 프롬프트 버전 LLM 해설과 FALLBACK 기업 공시뿐이다. HIDDEN·SKIPPED·템플릿 해설은 아니다")
	void findsRegenerationTargets() {
		long oldVersion = item(DAY, UpdateStatus.EXPLAINED, NOW);
		mapper.upsertExplanation(oldVersion, CONTENT, "m", "v1", "{}", NOW);
		long currentVersion = item(DAY, UpdateStatus.EXPLAINED, NOW);
		mapper.upsertExplanation(currentVersion, CONTENT, "m", "v2", "{}", NOW);
		long template = item(DAY, UpdateStatus.EXPLAINED, NOW);
		jdbc.update("INSERT INTO update_explanation (update_item_id, content, generator, created_at) "
			+ "VALUES (?, ?, 'TEMPLATE', ?)", template, CONTENT, NOW);
		long fallback = item(DAY, UpdateStatus.FALLBACK, NOW);
		long hidden = item(DAY, UpdateStatus.HIDDEN, NOW);
		mapper.upsertExplanation(hidden, CONTENT, "m", "v1", "{}", NOW);
		long skipped = item(DAY, UpdateStatus.SKIPPED, NOW);
		long[] all = {oldVersion, currentVersion, template, fallback, hidden, skipped};

		assertThat(mine(mapper.findRegenerationTargets(UpdateRegeneration.OLD_PROMPT_VERSION, "v2"), all))
			.extracting(UpdateExplainTarget::id).containsExactly(oldVersion);
		assertThat(mine(mapper.findRegenerationTargets(UpdateRegeneration.FALLBACK, "v2"), all))
			.extracting(UpdateExplainTarget::id).containsExactly(fallback);
	}

	@Test
	@DisplayName("발표일에서 90일이 된 소식의 해설과 원문 발췌는 지우고 소식 원본은 남긴다")
	void deletesExpiredTextAndExplanationKeepsItem() {
		LocalDate lastExpired = DAY.minusDays(90);
		long expired = item(lastExpired, UpdateStatus.EXPLAINED, NOW);
		long kept = item(lastExpired.plusDays(1), UpdateStatus.EXPLAINED, NOW);
		for (long id : new long[] {expired, kept}) {
			itemMapper.insertSourceText(id, "원문", "c".repeat(64), NOW);
			mapper.upsertExplanation(id, CONTENT, "m", "v1", "{}", NOW);
		}

		mapper.deleteSourceTextsPublishedOnOrBefore(lastExpired);
		mapper.deleteExplanationsPublishedOnOrBefore(lastExpired);

		assertThat(count("update_source_text", expired)).isZero();
		assertThat(count("update_explanation", expired)).isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM update_item WHERE id = ?", Integer.class, expired))
			.isEqualTo(1);
		assertThat(count("update_source_text", kept)).isEqualTo(1);
		assertThat(count("update_explanation", kept)).isEqualTo(1);
	}

	private long item(LocalDate publishedDate, UpdateStatus status, LocalDateTime createdAt) {
		String key = "2997" + String.format("%010d", ++sequence);
		itemMapper.insert(new NewUpdateItem(UpdateSource.DART, key, UpdateType.RIGHTS_OFFERING,
			"주요사항보고서(유상증자결정)", publishedDate, null, "https://dart.fss.or.kr/dsaf001/main.do?rcpNo=" + key,
			companyId, null, false, status), createdAt);
		return itemMapper.findId(UpdateSource.DART, key);
	}

	private static List<UpdateExplainTarget> mine(List<UpdateExplainTarget> targets, long... ids) {
		List<Long> mine = java.util.Arrays.stream(ids).boxed().toList();
		return targets.stream().filter(target -> mine.contains(target.id())).toList();
	}

	private Map<String, Object> status(long id) {
		return jdbc.queryForMap("SELECT status, attempt_count, last_error FROM update_item WHERE id = ?", id);
	}

	private int count(String table, long id) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE update_item_id = ?", Integer.class, id);
	}
}
