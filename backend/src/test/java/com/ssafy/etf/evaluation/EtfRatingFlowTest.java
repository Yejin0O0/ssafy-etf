package com.ssafy.etf.evaluation;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.etf.EtfErrorCode;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.ErrorCode;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;

/**
 * ETF 평가 남기기·결과 보기를 실제 테이블로 확인한다 (MVP-D08·D09, Issue #238).
 */
@DbTest
@Import({EtfRatingService.class, EtfRatingFlowTest.Config.class})
class EtfRatingFlowTest {

	private static final Instant START = Instant.parse("2026-12-14T00:00:00Z");
	private static final String TICKER = "D38001";

	@Autowired
	private EtfRatingService service;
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
	@DisplayName("같은 LIKE를 두 번 보내도 한 행이고 결과가 같다")
	void likeTwiceIsOneRow() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "LISTED");

		EtfRatingResponse first = service.put(memberId, TICKER, EtfRatingChoice.LIKE);
		EtfRatingResponse second = service.put(memberId, TICKER, EtfRatingChoice.LIKE);

		assertThat(second).isEqualTo(first);
		assertThat(first).isEqualTo(new EtfRatingResponse(1, 1, false, EtfRating.LIKE));
		assertThat(countRows(TICKER)).isEqualTo(1);
	}

	@Test
	@DisplayName("같은 요청을 다시 보내면 처음 남긴 시각과 마지막 변경 시각이 그대로다")
	void repeatedRequestKeepsTimestamps() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "LISTED");
		service.put(memberId, TICKER, EtfRatingChoice.LIKE);
		clock.advance(Duration.ofMinutes(10));

		service.put(memberId, TICKER, EtfRatingChoice.LIKE);

		assertThat(timestamps(memberId)).containsExactly(START, START);
	}

	@Test
	@DisplayName("DISLIKE를 보내면 한 행 그대로 별로예요로 바뀌고 마지막 변경 시각만 달라진다")
	void dislikeChangesRating() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "LISTED");
		service.put(memberId, TICKER, EtfRatingChoice.LIKE);
		clock.advance(Duration.ofMinutes(10));

		EtfRatingResponse changed = service.put(memberId, TICKER, EtfRatingChoice.DISLIKE);

		assertThat(changed).isEqualTo(new EtfRatingResponse(1, 0, false, EtfRating.DISLIKE));
		assertThat(countRows(TICKER)).isEqualTo(1);
		assertThat(timestamps(memberId)).containsExactly(START, START.plus(Duration.ofMinutes(10)));
	}

	@Test
	@DisplayName("NONE을 보내면 행이 지워지고, 평가가 없을 때 NONE을 보내도 성공한다")
	void noneDeletesRow() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "LISTED");
		service.put(memberId, TICKER, EtfRatingChoice.LIKE);

		EtfRatingResponse cancelled = service.put(memberId, TICKER, EtfRatingChoice.NONE);
		EtfRatingResponse again = service.put(memberId, TICKER, EtfRatingChoice.NONE);

		assertThat(cancelled).isEqualTo(new EtfRatingResponse(0, 0, false, null));
		assertThat(again).isEqualTo(cancelled);
		assertThat(countRows(TICKER)).isZero();
	}

	@Test
	@DisplayName("회원 둘의 평가는 합산하고 내 평가는 내 것만 돌려준다")
	void sumsTwoMembers() {
		long first = insertMember("평가회원1");
		long second = insertMember("평가회원2");
		insertEtf(TICKER, "LISTED");

		service.put(first, TICKER, EtfRatingChoice.LIKE);
		EtfRatingResponse afterSecond = service.put(second, TICKER, EtfRatingChoice.DISLIKE);

		assertThat(afterSecond).isEqualTo(new EtfRatingResponse(2, 1, false, EtfRating.DISLIKE));
		assertThat(service.get(TICKER, first)).isEqualTo(new EtfRatingResponse(2, 1, false, EtfRating.LIKE));
		assertThat(service.get(TICKER, null)).isEqualTo(new EtfRatingResponse(2, 1, false, null));
	}

	@Test
	@DisplayName("평가가 없는 ETF는 0명이고 시연용 예시 평가 표시도 없다")
	void emptyRatingOfEtf() {
		insertEtf(TICKER, "LISTED");

		assertThat(service.get(TICKER, null)).isEqualTo(new EtfRatingResponse(0, 0, false, null));
	}

	@Test
	@DisplayName("시연용 예시 평가는 실제 평가에 더해 합계와 좋아요 수에 들어가고 예시 포함으로 표시된다")
	void addsDemoRatings() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "LISTED");
		jdbc.update("INSERT INTO etf_rating_demo (etf_ticker, like_count, dislike_count) VALUES (?, 3, 1)", TICKER);

		assertThat(service.get(TICKER, null)).isEqualTo(new EtfRatingResponse(4, 3, true, null));
		assertThat(service.put(memberId, TICKER, EtfRatingChoice.LIKE))
			.isEqualTo(new EtfRatingResponse(5, 4, true, EtfRating.LIKE));
	}

	@Test
	@DisplayName("시연용 예시 평가가 0건이어도 행이 있으면 예시 포함으로 표시한다")
	void demoRowWithZeroCountsStillMarksDemoIncluded() {
		insertEtf(TICKER, "LISTED");
		jdbc.update("INSERT INTO etf_rating_demo (etf_ticker, like_count, dislike_count) VALUES (?, 0, 0)", TICKER);

		assertThat(service.get(TICKER, null)).isEqualTo(new EtfRatingResponse(0, 0, true, null));
	}

	@Test
	@DisplayName("회원이 탈퇴하면 그 회원의 평가는 결과에서 빠진다")
	void withdrawnMemberRatingLeavesResult() {
		long leaving = insertMember("평가회원1");
		long staying = insertMember("평가회원2");
		insertEtf(TICKER, "LISTED");
		// 같은 테스트 트랜잭션의 MyBatis 1차 캐시가 직접 지운 결과를 가리지 않게 평가는 JDBC로 넣는다
		insertRating(leaving, TICKER, "LIKE");
		insertRating(staying, TICKER, "DISLIKE");

		jdbc.update("DELETE FROM member WHERE id = ?", leaving);

		assertThat(service.get(TICKER, null)).isEqualTo(new EtfRatingResponse(1, 0, false, null));
	}

	@Test
	@DisplayName("상장폐지 ETF에 보내면 ETF_DELISTED이고 기존 평가 행은 지워지거나 바뀌지 않는다")
	void delistedEtfRejectsAndKeepsRows() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "LISTED");
		service.put(memberId, TICKER, EtfRatingChoice.LIKE);
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = ?", TICKER);

		assertThat(errorCodeOf(() -> service.put(memberId, TICKER, EtfRatingChoice.NONE)))
			.isEqualTo(EtfErrorCode.ETF_DELISTED);
		assertThat(errorCodeOf(() -> service.put(memberId, TICKER, EtfRatingChoice.DISLIKE)))
			.isEqualTo(EtfErrorCode.ETF_DELISTED);
		assertThat(jdbc.queryForObject("SELECT rating FROM etf_rating WHERE member_id = ?", String.class, memberId))
			.isEqualTo("LIKE");
	}

	@Test
	@DisplayName("상장폐지 ETF에 새 평가도 남길 수 없다")
	void delistedEtfRejectsNewRating() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "DELISTED");

		assertThat(errorCodeOf(() -> service.put(memberId, TICKER, EtfRatingChoice.LIKE)))
			.isEqualTo(EtfErrorCode.ETF_DELISTED);
		assertThat(countRows(TICKER)).isZero();
	}

	@Test
	@DisplayName("없는 종목코드는 조회·평가 모두 ETF_NOT_FOUND다")
	void unknownTicker() {
		long memberId = insertMember("평가회원1");

		assertThat(errorCodeOf(() -> service.get("D99999", null))).isEqualTo(EtfErrorCode.ETF_NOT_FOUND);
		assertThat(errorCodeOf(() -> service.put(memberId, "D99999", EtfRatingChoice.LIKE)))
			.isEqualTo(EtfErrorCode.ETF_NOT_FOUND);
	}

	@Test
	@DisplayName("대소문자가 다른 종목코드는 다른 코드로 보고 ETF_NOT_FOUND다")
	void tickerIsCaseSensitive() {
		long memberId = insertMember("평가회원1");
		insertEtf(TICKER, "LISTED");

		assertThat(errorCodeOf(() -> service.put(memberId, "d38001", EtfRatingChoice.LIKE)))
			.isEqualTo(EtfErrorCode.ETF_NOT_FOUND);
		assertThat(countRows(TICKER)).isZero();
	}

	@Test
	@DisplayName("평가 중 회원이 없으면 MEMBER_NOT_FOUND다")
	void missingMember() {
		insertEtf(TICKER, "LISTED");

		assertThat(errorCodeOf(() -> service.put(-1L, TICKER, EtfRatingChoice.LIKE)))
			.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 회원이 같은 ETF에 LIKE를 동시에 여러 번 보내도 모두 성공하고 행은 하나다")
	void concurrentSameLikeKeepsOneRow() throws Exception {
		int threads = 8;
		String ticker = "D38002";
		long memberId = insertMember("동시평가회원");
		insertEtf(ticker, "LISTED");
		ExecutorService executor = Executors.newFixedThreadPool(threads);
		try {
			CountDownLatch ready = new CountDownLatch(threads);
			List<Callable<EtfRatingResponse>> puts = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				puts.add(() -> {
					ready.countDown();
					ready.await();
					return service.put(memberId, ticker, EtfRatingChoice.LIKE);
				});
			}
			List<EtfRatingResponse> results = new ArrayList<>();
			for (Future<EtfRatingResponse> result : executor.invokeAll(puts)) {
				// 하나라도 예외(데드락·중복 키)로 끝났다면 여기서 ExecutionException으로 드러난다
				results.add(result.get());
			}

			assertThat(results).hasSize(threads)
				.allSatisfy(response -> assertThat(response).isEqualTo(new EtfRatingResponse(1, 1, false,
					EtfRating.LIKE)));
			assertThat(countRows(ticker)).isEqualTo(1);
			assertThat(jdbc.queryForObject("SELECT rating FROM etf_rating WHERE etf_ticker = ?", String.class, ticker))
				.isEqualTo("LIKE");
		} finally {
			executor.shutdownNow();
			// 트랜잭션 밖이라 직접 지운다. 평가는 회원·ETF와 함께 지워진다
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
			jdbc.update("DELETE FROM etf WHERE ticker = ?", ticker);
		}
	}

	private long insertMember(String nickname) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, now, now, now);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void insertEtf(String ticker, String listingStatus) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "테스트ETF" + ticker, listingStatus, now, now);
	}

	private void insertRating(long memberId, String ticker, String rating) {
		Timestamp now = Timestamp.from(START);
		jdbc.update("INSERT INTO etf_rating (member_id, etf_ticker, rating, created_at, updated_at) "
			+ "VALUES (?, ?, ?, ?, ?)", memberId, ticker, rating, now, now);
	}

	private int countRows(String ticker) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM etf_rating WHERE etf_ticker = ?", Integer.class, ticker);
	}

	/** 처음 남긴 시각과 마지막 변경 시각 */
	private Instant[] timestamps(long memberId) {
		return jdbc.queryForObject("SELECT created_at, updated_at FROM etf_rating WHERE member_id = ?",
			(rs, rowNum) -> new Instant[] {rs.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC),
				rs.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC)},
			memberId);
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
