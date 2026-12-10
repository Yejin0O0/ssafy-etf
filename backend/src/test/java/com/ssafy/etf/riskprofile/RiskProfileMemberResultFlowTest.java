package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.ErrorCode;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * 회원 결과 조회를 실제 테이블로 확인한다 (MVP-T06, MVP-T12, Issue #109).
 */
@DbTest
@Import({RiskProfileResultService.class, RiskProfileConfig.class, RiskProfileMemberResultFlowTest.Config.class})
class RiskProfileMemberResultFlowTest {

	private static final Instant START = Instant.parse("2026-12-10T00:00:00Z");

	@Autowired
	private RiskProfileResultService riskProfileResultService;
	@Autowired
	private RiskProfileQuestions questions;
	@Autowired
	private MutableClock clock;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		clock.advance(Duration.between(clock.instant(), START));
	}

	@Test
	@DisplayName("테스트를 마친 회원은 저장된 최신 결과의 유형·추천 조건·축별 근거·문항 버전·완료 시각·version을 받는다")
	void memberReadsLatestResult() {
		long memberId = insertMember("투자자1");
		RiskProfileSubmitResult submitted = submit(memberId, 1, 1);

		RiskProfileMemberResult result = riskProfileResultService.getMemberResult(memberId);

		assertThat(result.score()).isEqualTo(submitted.score());
		assertThat(result.score().profileType()).isEqualTo("S-M-I");
		assertThat(result.score().investmentPeriod()).isEqualTo("1년 안");
		assertThat(result.score().interestTopic()).isEqualTo("반도체");
		assertThat(result.score().axes()).extracting(RiskProfileScore.Axis::reason)
			.containsExactlyElementsOf(submitted.score().axes().stream().map(RiskProfileScore.Axis::reason).toList());
		assertThat(result.questionVersion()).isEqualTo(questions.questionVersion());
		assertThat(result.questionVersionChanged()).isFalse();
		assertThat(result.completedAt()).isEqualTo(LocalDateTime.parse("2026-12-10T00:00:00"));
		assertThat(result.version()).isEqualTo(1L);
	}

	@Test
	@DisplayName("다시 테스트하면 새 결과가 오고 version이 올라 있다")
	void retakeReturnsNewResultWithHigherVersion() {
		long memberId = insertMember("투자자1");
		submit(memberId, 1, 1);
		clock.advance(Duration.ofMinutes(5));
		submit(memberId, 2, 3);

		RiskProfileMemberResult result = riskProfileResultService.getMemberResult(memberId);

		assertThat(result.score().profileType()).isEqualTo("D-M-I");
		assertThat(result.score().investmentPeriod()).isEqualTo("3년+");
		assertThat(result.completedAt()).isEqualTo(LocalDateTime.parse("2026-12-10T00:05:00"));
		assertThat(result.version()).isEqualTo(2L);
	}

	@Test
	@DisplayName("테스트를 하지 않은 회원은 RISK_PROFILE_RESULT_NOT_FOUND다")
	void memberWithoutResult() {
		long memberId = insertMember("투자자1");

		assertThat(errorCodeOf(() -> riskProfileResultService.getMemberResult(memberId)))
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_RESULT_NOT_FOUND);
		assertThat(riskProfileResultService.findMemberResult(memberId)).isEmpty();
	}

	@Test
	@DisplayName("처리 중 탈퇴해 회원이 없으면 결과 없음과 구분해 MEMBER_NOT_FOUND다")
	void withdrawnMember() {
		long memberId = insertMember("투자자1");
		submit(memberId, 1, 1);
		jdbc.update("DELETE FROM member WHERE id = ?", memberId);

		assertThat(errorCodeOf(() -> riskProfileResultService.getMemberResult(memberId)))
			.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
	}

	@Test
	@DisplayName("저장된 문항 버전이 지금과 다르면 근거 문장은 null이고 버전이 바뀌었다고 알린다. 유형·추천 조건·위험 한도는 그대로다")
	void changedQuestionVersionHidesReasons() {
		long memberId = insertMember("투자자1");
		RiskProfileSubmitResult submitted = submit(memberId, 2, 2);
		int oldVersion = questions.questionVersion() - 1;
		jdbc.update("UPDATE risk_profile_result SET question_version = ? WHERE member_id = ?", oldVersion, memberId);

		RiskProfileMemberResult result = riskProfileResultService.getMemberResult(memberId);

		assertThat(result.questionVersion()).isEqualTo(oldVersion);
		assertThat(result.questionVersionChanged()).isTrue();
		assertThat(result.score().axes()).extracting(RiskProfileScore.Axis::reason).containsOnlyNulls();
		assertThat(result.score().axes()).extracting(RiskProfileScore.Axis::side).containsExactly("D", "M", "I");
		assertThat(result.score().profileType()).isEqualTo(submitted.score().profileType());
		assertThat(result.score().investmentPeriod()).isEqualTo(submitted.score().investmentPeriod());
		assertThat(result.score().interestTopic()).isEqualTo(submitted.score().interestTopic());
		assertThat(result.score().riskLimit()).isEqualTo(submitted.score().riskLimit());
	}

	@Test
	@DisplayName("위험 한도가 제출 때 받은 값과 같다 (흔들림 S/D × 투자 기간 세 가지)")
	void riskLimitMatchesSubmission() {
		int seq = 0;
		for (int swing : List.of(1, 2)) {
			for (int period : List.of(1, 2, 3)) {
				long memberId = insertMember("투자자" + ++seq);
				RiskProfileSubmitResult submitted = submit(memberId, swing, period);

				assertThat(riskProfileResultService.getMemberResult(memberId).score().riskLimit())
					.as("swing=%d, period=%d", swing, period)
					.isEqualTo(submitted.score().riskLimit());
			}
		}
	}

	@Test
	@DisplayName("두 회원이 각자 테스트하면 각자 자기 결과만 받는다")
	void eachMemberReadsOwnResult() {
		long first = insertMember("투자자1");
		long second = insertMember("투자자2");
		submit(first, 1, 1);
		submit(second, 2, 3);

		assertThat(riskProfileResultService.getMemberResult(first).score().profileType()).isEqualTo("S-M-I");
		assertThat(riskProfileResultService.getMemberResult(second).score().profileType()).isEqualTo("D-M-I");
	}

	/** 흔들림 축만 고르고(1=S, 2=D) 나머지는 M·I, 투자 기간은 q10 순번, 관심 분야는 반도체 */
	private RiskProfileSubmitResult submit(long memberId, int swing, int period) {
		List<RiskProfileAnswer> answers = RiskProfileScoringTest
			.answers(swing, swing, swing, 1, 1, 1, 1, 1, 1, period, 1).entrySet().stream()
			.map(entry -> new RiskProfileAnswer(entry.getKey(), entry.getValue()))
			.toList();
		return riskProfileResultService.submit(memberId, new RiskProfileSubmission(UUID.randomUUID().toString(),
			questions.questionVersion(), answers, "home", null));
	}

	private long insertMember(String nickname) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, now, now, now);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private static ErrorCode errorCodeOf(Runnable action) {
		return catchThrowableOfType(BusinessException.class, action::run).getErrorCode();
	}

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(START);
		}
	}
}
