package com.ssafy.etf.interestetf;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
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
 * 관심 ETF 추가·해제를 실제 테이블로 확인한다 (MVP-W01·W02, Issue #40).
 */
@DbTest
@Import({InterestEtfService.class, InterestEtfFlowTest.Config.class})
class InterestEtfFlowTest {

	private static final Instant START = Instant.parse("2026-12-08T00:00:00Z");

	@Autowired
	private InterestEtfService interestEtfService;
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
	@DisplayName("같은 ETF를 여러 번 추가해도 한 행이고 찜한 시각은 처음 추가한 시각이다")
	void addIsIdempotent() {
		long memberId = insertMember("투자자1");
		insertEtf("069500", "LISTED");
		Instant firstAddedAt = clock.instant();

		InterestEtf first = interestEtfService.add(memberId, "069500");
		clock.advance(Duration.ofMinutes(10));
		InterestEtf second = interestEtfService.add(memberId, "069500");

		assertThat(first.addedAt()).isEqualTo(firstAddedAt);
		assertThat(second).isEqualTo(first);
		assertThat(countInterestEtfs(memberId)).isEqualTo(1);
		assertThat(addedAt(memberId, "069500")).isEqualTo(firstAddedAt);
		assertThat(jdbc.queryForObject(
			"SELECT DATE_FORMAT(created_at, '%Y-%m-%dT%H:%i:%s') FROM interest_etf "
				+ "WHERE member_id = ? AND etf_ticker = ?",
			String.class, memberId, "069500")).isEqualTo("2026-12-08T00:00:00");
	}

	@Test
	@DisplayName("나노초가 포함된 시각도 최초 추가와 재추가 응답이 같고 DB 저장값과 일치한다")
	void addWithNanosecondsKeepsStoredAddedAt() {
		long memberId = insertMember("투자자1");
		insertEtf("069500", "LISTED");
		clock.advance(Duration.ofNanos(123456789));
		Instant expected = clock.instant().truncatedTo(ChronoUnit.MICROS);

		InterestEtf first = interestEtfService.add(memberId, "069500");
		clock.advance(Duration.ofMinutes(10));
		InterestEtf second = interestEtfService.add(memberId, "069500");

		assertThat(first.addedAt()).isEqualTo(expected);
		assertThat(second.addedAt()).isEqualTo(expected);
		assertThat(addedAt(memberId, "069500")).isEqualTo(expected);
		assertThat(countInterestEtfs(memberId)).isEqualTo(1);
	}

	@Test
	@DisplayName("해제는 여러 번 보내도 성공하고, 찜하지 않은 ETF를 해제해도 성공한다")
	void removeIsIdempotent() {
		long memberId = insertMember("투자자1");
		insertEtf("069500", "LISTED");
		interestEtfService.add(memberId, "069500");

		interestEtfService.remove(memberId, "069500");
		interestEtfService.remove(memberId, "069500");

		assertThat(countInterestEtfs(memberId)).isZero();
	}

	@Test
	@DisplayName("29개 상태에서 추가하면 성공하고, 30개 상태에서 새 ETF를 추가하면 INTEREST_ETF_LIMIT_EXCEEDED다")
	void rejectsThirtyFirstEtf() {
		long memberId = insertMember("투자자1");
		fillInterestEtfs(memberId, 29);
		insertEtf("100029", "LISTED");
		insertEtf("100030", "LISTED");

		interestEtfService.add(memberId, "100029");

		assertThat(errorCodeOf(() -> interestEtfService.add(memberId, "100030")))
			.isEqualTo(InterestEtfErrorCode.INTEREST_ETF_LIMIT_EXCEEDED);
		assertThat(countInterestEtfs(memberId)).isEqualTo(30);
	}

	@Test
	@DisplayName("30개 상태에서 이미 찜한 ETF를 다시 추가하면 성공한다")
	void readdingExistingEtfAtLimitSucceeds() {
		long memberId = insertMember("투자자1");
		fillInterestEtfs(memberId, 30);

		assertThat(interestEtfService.add(memberId, "100000").ticker()).isEqualTo("100000");
		assertThat(countInterestEtfs(memberId)).isEqualTo(30);
	}

	@Test
	@DisplayName("해제 뒤 다시 추가하면 찜한 시각이 새로 추가한 시각이다")
	void readdAfterRemoveHasNewAddedAt() {
		long memberId = insertMember("투자자1");
		insertEtf("069500", "LISTED");
		interestEtfService.add(memberId, "069500");
		interestEtfService.remove(memberId, "069500");
		clock.advance(Duration.ofHours(1));
		Instant readdedAt = clock.instant();

		assertThat(interestEtfService.add(memberId, "069500").addedAt()).isEqualTo(readdedAt);
		assertThat(addedAt(memberId, "069500")).isEqualTo(readdedAt);
	}

	@Test
	@DisplayName("ETF 기본 데이터에 없는 종목코드는 추가·해제 모두 ETF_NOT_FOUND다")
	void rejectsUnknownTicker() {
		long memberId = insertMember("투자자1");

		assertThat(errorCodeOf(() -> interestEtfService.add(memberId, "999999")))
			.isEqualTo(EtfErrorCode.ETF_NOT_FOUND);
		assertThat(errorCodeOf(() -> interestEtfService.remove(memberId, "999999")))
			.isEqualTo(EtfErrorCode.ETF_NOT_FOUND);
	}

	@Test
	@DisplayName("0으로 시작하는 종목코드는 앞자리 0을 그대로 저장한다")
	void keepsLeadingZeroOfTicker() {
		long memberId = insertMember("투자자1");
		insertEtf("005930", "LISTED");

		interestEtfService.add(memberId, "005930");

		assertThat(jdbc.queryForObject("SELECT etf_ticker FROM interest_etf WHERE member_id = ?", String.class,
			memberId)).isEqualTo("005930");
	}

	@Test
	@DisplayName("상장폐지된 ETF도 추가할 수 있다")
	void acceptsDelistedEtf() {
		long memberId = insertMember("투자자1");
		insertEtf("123450", "DELISTED");

		interestEtfService.add(memberId, "123450");

		assertThat(countInterestEtfs(memberId)).isEqualTo(1);
	}

	@Test
	@DisplayName("회원이 탈퇴하면 그 회원의 관심 ETF가 남지 않는다")
	void deletesInterestEtfsWhenMemberLeaves() {
		long memberId = insertMember("투자자1");
		long otherId = insertMember("투자자2");
		insertEtf("069500", "LISTED");
		interestEtfService.add(memberId, "069500");
		interestEtfService.add(otherId, "069500");

		jdbc.update("DELETE FROM member WHERE id = ?", memberId);

		assertThat(countInterestEtfs(memberId)).isZero();
		assertThat(countInterestEtfs(otherId)).isEqualTo(1);
	}

	@Test
	@DisplayName("추가 중 회원이 없으면 MEMBER_NOT_FOUND다")
	void rejectsMissingMember() {
		insertEtf("069500", "LISTED");

		assertThat(errorCodeOf(() -> interestEtfService.add(-1L, "069500")))
			.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("29개 상태에서 서로 다른 ETF를 동시에 추가하면 하나만 성공하고 나머지는 INTEREST_ETF_LIMIT_EXCEEDED다")
	void allowsOnlyOneOfConcurrentAddsAtTwentyNine() throws Exception {
		long memberId = insertMember("동시추가회원");
		ExecutorService executor = Executors.newFixedThreadPool(5);
		try {
			fillInterestEtfs(memberId, 29);
			List<String> tickers = List.of("200001", "200002", "200003", "200004", "200005");
			tickers.forEach(ticker -> insertEtf(ticker, "LISTED"));
			CountDownLatch ready = new CountDownLatch(tickers.size());
			List<Callable<Object>> adds = new ArrayList<>();
			for (String ticker : tickers) {
				adds.add(() -> {
					ready.countDown();
					ready.await();
					try {
						return interestEtfService.add(memberId, ticker);
					} catch (BusinessException ex) {
						return ex.getErrorCode();
					}
				});
			}
			List<Object> results = new ArrayList<>();
			for (Future<Object> result : executor.invokeAll(adds)) {
				results.add(result.get());
			}

			assertThat(results).filteredOn(InterestEtf.class::isInstance).hasSize(1);
			assertThat(results).filteredOn(InterestEtfErrorCode.INTEREST_ETF_LIMIT_EXCEEDED::equals).hasSize(4);
			assertThat(countInterestEtfs(memberId)).isEqualTo(30);
		} finally {
			executor.shutdownNow();
			// 트랜잭션 밖이라 직접 지운다. 관심 ETF는 회원과 함께 지워진다
			jdbc.update("DELETE FROM member WHERE id = ?", memberId);
			for (int i = 0; i < 29; i++) {
				jdbc.update("DELETE FROM etf WHERE ticker = ?", String.valueOf(100000 + i));
			}
			for (String ticker : List.of("200001", "200002", "200003", "200004", "200005")) {
				jdbc.update("DELETE FROM etf WHERE ticker = ?", ticker);
			}
		}
	}

	/** {@code 100000}부터 {@code count}개의 ETF를 만들어 찜해 둔다 */
	private void fillInterestEtfs(long memberId, int count) {
		for (int i = 0; i < count; i++) {
			String ticker = String.valueOf(100000 + i);
			insertEtf(ticker, "LISTED");
			jdbc.update("INSERT INTO interest_etf (member_id, etf_ticker, created_at) VALUES (?, ?, ?)", memberId,
				ticker, Timestamp.from(START));
		}
	}

	private long insertMember(String nickname) {
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES (?, 'USER', 'v1', ?, ?, ?)", nickname, Timestamp.from(START), Timestamp.from(START),
			Timestamp.from(START));
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = ?", Long.class, nickname);
	}

	private void insertEtf(String ticker, String listingStatus) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
			ticker, "테스트ETF" + ticker, listingStatus, Timestamp.from(START), Timestamp.from(START));
	}

	private int countInterestEtfs(long memberId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM interest_etf WHERE member_id = ?", Integer.class, memberId);
	}

	private Instant addedAt(long memberId, String ticker) {
		return jdbc.queryForObject("SELECT created_at FROM interest_etf WHERE member_id = ? AND etf_ticker = ?",
			LocalDateTime.class, memberId, ticker).toInstant(ZoneOffset.UTC);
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
