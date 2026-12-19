package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.global.config.DummyEtfScript;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.DbTest;

import tools.jackson.databind.json.JsonMapper;

/**
 * 더미 ETF 소식(dummy-data/R__updates.sql)으로 소식 화면의 경우를 모두 볼 수 있다 (UPD-01~05, Issue #349).
 * <p>
 * R__etf.sql 뒤에 스크립트를 테스트 트랜잭션 안에서 직접 실행하고 롤백한다(DummyEtfDataTest와 같은 방식).
 */
@DbTest
class UpdateDummyDataTest {

	/** 더미 데이터를 적용하고 조회하는 때. 수요일 13:00 뒤라 기대 기준일은 화요일이다 */
	private static final Instant NOW = LocalDateTime.parse("2027-03-10T14:00").atZone(TradingCalendar.KOREA)
		.toInstant();
	private static final TradingCalendar CALENDAR = new TradingCalendar(List.of());

	@Autowired
	private DataSource dataSource;
	@Autowired
	private UpdateQueryMapper mapper;

	private JdbcTemplate jdbc;
	private UpdateQueryService service;

	@BeforeEach
	void applyDummyData() {
		jdbc = new JdbcTemplate(dataSource);
		DummyEtfScript.apply(dataSource, CALENDAR, NOW);
		DummyEtfScript.apply(dataSource, CALENDAR, NOW, Path.of("dummy-data", "R__updates.sql"));
		service = new UpdateQueryService(mapper, Clock.fixed(NOW, TradingCalendar.KOREA), JsonMapper.builder().build());
	}

	@Test
	@DisplayName("비회원 화면: 기준 시각, 기준금리 상단 카드, 주 묶음, 정정본만, 기본 문구가 있고 빼야 할 소식은 없다")
	void guestScreen() {
		UpdatesResponse response = service.getUpdates(null);

		assertThat(response.asOf()).isNotNull();
		assertThat(response.headline().update().updateType()).isEqualTo(UpdateType.BASE_RATE);
		assertThat(response.interest()).isNull();
		List<UpdateListItemResponse> items = response.market().stream().map(UpdateMarketRowResponse::update)
			.filter(Objects::nonNull).toList();
		assertThat(items).extracting(UpdateListItemResponse::id).contains(id("DUMMY-DART-0001"),
			id("DUMMY-DART-0003"), id("DUMMY-DART-0004"), id("DUMMY-SEC-0001"), id("DUMMY-SEC-0002"))
			.doesNotContain(id("DUMMY-DART-0002"), id("DUMMY-DART-0005"), id("DUMMY-DART-0006"),
				id("DUMMY-DART-0007"), id("DUMMY-DART-0008"));
		assertThat(items).extracting(UpdateListItemResponse::updateType)
			.doesNotContain(UpdateType.DISTRIBUTION, UpdateType.NAME_CHANGE);
		assertThat(items).extracting(UpdateListItemResponse::title).noneMatch(title -> title.startsWith("8-K"));
		assertThat(items).filteredOn(item -> item.id() == id("DUMMY-DART-0004")).singleElement()
			.satisfies(item -> assertThat(item.summary()).isNull());
		assertThat(items).filteredOn(item -> item.id() == id("DUMMY-DART-0001")).singleElement()
			.satisfies(item -> assertThat(item.relatedEtfInfo().holdingEtfCount()).isGreaterThan(1));
		assertThat(response.market()).filteredOn(row -> row.type() == UpdateMarketRowType.WEEK_GROUP)
			.anySatisfy(row -> assertThat(row.weekGroup().etfs()).hasSizeGreaterThan(1));
	}

	@Test
	@DisplayName("상세: 정정된 원 공시, 담은 ETF 수 0, 보관 기간 지남, 상장폐지 안내, 찾을 수 없음이 있다")
	void detailStates() {
		assertThat(service.getUpdate(id("DUMMY-DART-0002"), null).correctedBy()).isEqualTo(id("DUMMY-DART-0003"));
		UpdateDetailResponse unheld = service.getUpdate(id("DUMMY-DART-0005"), null);
		assertThat(unheld.relatedEtfInfo().holdingEtfCount()).isZero();
		assertThat(unheld.nextAction()).isNull();
		assertThat(service.getUpdate(id("DUMMY-DART-0008"), null).expired()).isTrue();
		assertThat(service.getUpdate(id("DUMMY-ETF-0008"), null).nextAction().type())
			.isEqualTo(UpdateNextActionType.DELISTING_GUIDE);
		assertThat(service.getUpdate(id("DUMMY-SEC-0001"), null).nextAction().type())
			.isEqualTo(UpdateNextActionType.ETF_HOLDINGS);
		for (String hidden : List.of("DUMMY-DART-0006", "DUMMY-DART-0007", "DUMMY-DART-0009")) {
			assertThatThrownBy(() -> service.getUpdate(id(hidden), null)).isInstanceOf(BusinessException.class);
		}
	}

	@Test
	@DisplayName("관심 ETF를 담은 회원: 기업 공시 묶음, ETF 변경 소식만, 상장폐지 묶음, 변화 없는 ETF가 있다")
	void memberScreen() {
		long member = insertMember();
		for (String ticker : List.of("D00001", "D00021", "D00032", "D00016")) {
			jdbc.update("INSERT INTO interest_etf (member_id, etf_ticker, created_at) VALUES (?, ?, ?)", member, ticker,
				Timestamp.from(NOW));
		}

		UpdatesResponse response = service.getUpdates(member);

		assertThat(response.headline().update().updateType()).isIn(UpdateType.FEE_CHANGE, UpdateType.DELISTING);
		UpdateInterestResponse interest = response.interest();
		assertThat(interest.groups()).extracting(group -> group.etf().ticker()).containsExactlyInAnyOrder("D00001",
			"D00032");
		assertThat(interest.groups()).filteredOn(group -> group.etf().ticker().equals("D00001")).singleElement()
			.satisfies(group -> assertThat(group.updates()).extracting(UpdateListItemResponse::relatedEtfInfo)
				.anySatisfy(info -> assertThat(info.type()).isEqualTo(RelatedEtfInfoType.INTEREST_HOLDING)));
		assertThat(interest.quietEtfs()).extracting(quiet -> quiet.etf().ticker()).containsExactlyInAnyOrder("D00021",
			"D00016");
		assertThat(interest.quietEtfs()).filteredOn(quiet -> quiet.etf().ticker().equals("D00021")).singleElement()
			.satisfies(quiet -> assertThat(quiet.etfChangesOnly()).isTrue());
	}

	@Test
	@DisplayName("다시 적용해도 더미 소식이 늘지 않고 소식 ID가 그대로다")
	void reapplyKeepsCountAndIds() {
		int before = count();
		long earnings = id("DUMMY-DART-0001");
		long correction = id("DUMMY-DART-0003");
		DummyEtfScript.apply(dataSource, CALENDAR, NOW, Path.of("dummy-data", "R__updates.sql"));

		assertThat(count()).isEqualTo(before).isPositive();
		assertThat(id("DUMMY-DART-0001")).isEqualTo(earnings);
		assertThat(service.getUpdate(id("DUMMY-DART-0002"), null).correctedBy()).isEqualTo(correction);
	}

	@Test
	@DisplayName("구성종목 코드가 바뀐 뒤 다시 적용해도 소식은 새 코드의 기업에 잇고 예전 더미 기업은 지운다")
	void reapplyAfterHoldingCodeChange() {
		// 예전 코드로 만든 기업 행이 남아 있고 소식이 그 행을 가리키는 상태를 만든다
		jdbc.update("UPDATE update_company SET company_key = 'OLD001' WHERE market = 'US' AND cik = '9900001'");
		DummyEtfScript.apply(dataSource, CALENDAR, NOW, Path.of("dummy-data", "R__updates.sql"));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM update_company WHERE cik = '9900001'", Integer.class))
			.isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT c.company_key FROM update_item i JOIN update_company c "
			+ "ON c.id = i.company_id WHERE i.source_key = 'DUMMY-SEC-0001'", String.class)).isNotEqualTo("OLD001");
	}

	private int count() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM update_item WHERE source_key LIKE 'DUMMY%'", Integer.class);
	}

	private long id(String sourceKey) {
		return jdbc.queryForObject("SELECT id FROM update_item WHERE source_key = ?", Long.class, sourceKey);
	}

	private long insertMember() {
		Timestamp now = Timestamp.from(NOW);
		jdbc.update("INSERT INTO member (nickname, role, terms_version, terms_agreed_at, created_at, updated_at) "
			+ "VALUES ('소식더미회원', 'USER', 'v1', ?, ?, ?)", now, now, now);
		return jdbc.queryForObject("SELECT id FROM member WHERE nickname = '소식더미회원'", Long.class);
	}
}
