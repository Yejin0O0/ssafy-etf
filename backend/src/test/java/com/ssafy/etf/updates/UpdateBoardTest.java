package com.ssafy.etf.updates;

import static com.ssafy.etf.updates.UpdateBoardFixture.*;
import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * ETF 소식 화면과 상세를 만드는 계산 (UPD-02~05, Issue #349). 값은 모두 가짜다.
 */
class UpdateBoardTest {

	private final UpdateBoardFixture fx = new UpdateBoardFixture();

	@Nested
	@DisplayName("상단 카드")
	class Headline {

		@Test
		@DisplayName("비회원은 기준금리 > 담은 ETF 수 최대 공시 순으로 고른다")
		void guestOrder() {
			UpdateCompany big = fx.krCompany("000010", "가짜큰회사");
			fx.holdKr("E00001", "000010", "6").holdKr("E00002", "000010", "7");
			List<UpdateViewRow> rows = List.of(dart(1, big, daysAgo(0)), baseRate(2, daysAgo(5)));

			assertThat(fx.board(null).headline(rows).update().id()).isEqualTo(2);
			assertThat(fx.board(null).headline(rows.subList(0, 1)).update().id()).isEqualTo(1);
		}

		@Test
		@DisplayName("비회원은 담은 ETF 수가 더 큰 공시를 발표일이 더 늦은 공시보다 먼저 고른다")
		void guestPrefersHoldingEtfCount() {
			UpdateCompany many = fx.krCompany("000010", "가짜많이");
			UpdateCompany few = fx.krCompany("000020", "가짜적게");
			fx.holdKr("E00001", "000010", "6").holdKr("E00002", "000010", "6").holdKr("E00001", "000020", "9");

			UpdateHeadlineResponse headline = fx.board(null)
				.headline(List.of(dart(1, many, daysAgo(4)), dart(2, few, daysAgo(0))));

			assertThat(headline.update().id()).isEqualTo(1);
		}

		@Test
		@DisplayName("관심 ETF가 있는 회원은 관심 ETF 변화 > 기준금리 > 비중 최대 공시 순으로 고르고 분배금은 고르지 않는다")
		void memberOrder() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");
			fx.holdKr("E00001", "000010", "8");
			List<UpdateInterestEtfRow> interest = List.of(interest("E00001"));
			UpdateViewRow disclosure = dart(1, company, daysAgo(0));
			UpdateViewRow rate = baseRate(2, daysAgo(1));
			UpdateViewRow fee = etf(3, UpdateType.FEE_CHANGE, "E00001", daysAgo(3));
			UpdateViewRow distribution = etf(4, UpdateType.DISTRIBUTION, "E00001", daysAgo(0));

			assertThat(fx.board(interest).headline(List.of(disclosure, rate, fee, distribution)).update().id())
				.isEqualTo(3);
			assertThat(fx.board(interest).headline(List.of(disclosure, rate, distribution)).update().id())
				.isEqualTo(2);
			assertThat(fx.board(interest).headline(List.of(disclosure, distribution)).update().id()).isEqualTo(1);
			assertThat(fx.board(interest).headline(List.of(distribution)).type())
				.isEqualTo(UpdateHeadlineType.CONCEPT);
		}

		@Test
		@DisplayName("회원은 그 ETF 안 비중이 더 큰 공시를 발표일이 더 늦은 공시보다 먼저 고른다")
		void memberPrefersWeight() {
			UpdateCompany heavy = fx.krCompany("000010", "가짜무거운");
			UpdateCompany light = fx.krCompany("000020", "가짜가벼운");
			fx.holdKr("E00001", "000010", "9").holdKr("E00001", "000020", "6").holdKr("E00002", "000020", "6")
				.holdKr("E00003", "000020", "6");

			UpdateHeadlineResponse headline = fx.board(List.of(interest("E00001")))
				.headline(List.of(dart(1, heavy, daysAgo(5)), dart(2, light, daysAgo(0))));

			assertThat(headline.update().id()).isEqualTo(1);
		}

		@Test
		@DisplayName("순위 값과 발표일이 같으면 발표 시각이 아니라 소식 ID가 큰 것을 고른다")
		void tieBreaksByIdNotTime() {
			UpdateCompany first = fx.usCompany("FAKE-C", "9999931", "Fake First");
			UpdateCompany second = fx.usCompany("FAKE-D", "9999932", "Fake Second");
			fx.hold("E00001", "FAKE-C", "해외(뉴욕)", "6").hold("E00002", "FAKE-D", "해외(뉴욕)", "6");
			UpdateViewRow laterTime = sec(10, first, "9999931", "8-K 2.02", daysAgo(0),
				LocalDateTime.of(2026, 12, 17, 3, 0));
			UpdateViewRow largerId = sec(11, second, "9999932", "8-K 2.02", daysAgo(0),
				LocalDateTime.of(2026, 12, 17, 2, 0));

			assertThat(fx.board(null).headline(List.of(laterTime, largerId)).update().id()).isEqualTo(11);
		}

		@Test
		@DisplayName("소식이 없으면 이번 주 기본 개념 카드다")
		void conceptWhenEmpty() {
			UpdateHeadlineResponse headline = fx.board(null).headline(List.of());

			assertThat(headline.type()).isEqualTo(UpdateHeadlineType.CONCEPT);
			assertThat(headline.update()).isNull();
			assertThat(headline.conceptKey()).isEqualTo(UpdateConceptCard.ofWeek(TODAY));
		}

		@Test
		@DisplayName("담은 ETF 수가 0인 기업 공시는 후보가 아니다")
		void unheldIsNotCandidate() {
			UpdateCompany dropped = fx.krCompany("000010", "가짜빠진");
			fx.holdKr("E00001", "000010", "4.9");

			assertThat(fx.board(null).headline(List.of(dart(1, dropped, daysAgo(0)))).type())
				.isEqualTo(UpdateHeadlineType.CONCEPT);
		}

		@Test
		@DisplayName("상단 카드 소식은 상세와 같은 모양으로 해설과 다음 행동을 담는다")
		void headlineHasDetail() {
			UpdateHeadlineResponse headline = fx.board(null).headline(List.of(baseRate(1, daysAgo(0))));

			assertThat(headline.update().explanation().summary()).isEqualTo("가짜 한줄요약이에요.");
			assertThat(headline.update().nextAction().type()).isEqualTo(UpdateNextActionType.BASE_RATE_CONCEPT);
		}
	}

	@Nested
	@DisplayName("내 관심 ETF 소식")
	class Interest {

		@Test
		@DisplayName("비회원은 null, 관심 ETF가 없는 회원은 빈 묶음이다")
		void guestAndEmptyMember() {
			assertThat(fx.board(null).interest(List.of())).isNull();
			UpdateInterestResponse empty = fx.board(List.of()).interest(List.of());
			assertThat(empty.hasInterestEtfs()).isFalse();
			assertThat(empty.groups()).isEmpty();
			assertThat(empty.quietEtfs()).isEmpty();
		}

		@Test
		@DisplayName("그 ETF 안 비중 3%인 기업 공시는 없고 5%는 있으며, 본주 3%와 우선주 2.5%는 더해 있다")
		void weightThreshold() {
			UpdateCompany three = fx.krCompany("000010", "가짜3퍼센트");
			UpdateCompany five = fx.krCompany("000020", "가짜5퍼센트");
			UpdateCompany split = fx.krCompany("000030", "가짜본주우선주");
			fx.holdKr("E00001", "000010", "3").holdKr("E00001", "000020", "5").holdKr("E00001", "000030", "3")
				.holdKr("E00001", "000035", "2.5");

			UpdateInterestResponse interest = fx.board(List.of(interest("E00001"))).interest(
				List.of(dart(1, three, daysAgo(0)), dart(2, five, daysAgo(0)), dart(3, split, daysAgo(0))));

			assertThat(interest.groups()).singleElement().satisfies(group -> assertThat(group.updates())
				.extracting(UpdateListItemResponse::id).containsExactly(3L, 2L));
		}

		@Test
		@DisplayName("ETF별 최근 7일 소식을 모두 주고('+N건 더'로 펼친다), 기준금리는 넣지 않으며, 묶음은 최근 발표일 순이다")
		void previewAndOrder() {
			List<UpdateViewRow> rows = List.of(etf(1, UpdateType.FEE_CHANGE, "E00001", daysAgo(6)),
				etf(2, UpdateType.INDEX_CHANGE, "E00001", daysAgo(5)),
				etf(3, UpdateType.NAME_CHANGE, "E00001", daysAgo(4)),
				etf(4, UpdateType.DISTRIBUTION, "E00001", daysAgo(3)),
				etf(5, UpdateType.FEE_CHANGE, "E00002", daysAgo(1)), baseRate(6, daysAgo(0)));

			UpdateInterestResponse interest = fx.board(List.of(interest("E00001"), interest("E00002")))
				.interest(rows);

			assertThat(interest.groups()).extracting(group -> group.etf().ticker()).containsExactly("E00002",
				"E00001");
			UpdateInterestGroupResponse first = interest.groups().get(1);
			assertThat(first.updates()).extracting(UpdateListItemResponse::id).containsExactly(4L, 3L, 2L, 1L);
			assertThat(interest.groups()).flatExtracting(UpdateInterestGroupResponse::updates)
				.extracting(UpdateListItemResponse::updateType).doesNotContain(UpdateType.BASE_RATE);
		}

		@Test
		@DisplayName("한 공시가 관심 ETF 여러 묶음에 들면 묶음마다 그 ETF 안 비중을 준다")
		void groupWeightIsWithinThatEtf() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");
			fx.holdKr("E00001", "000010", "6").holdKr("E00002", "000010", "8");

			UpdateInterestResponse interest = fx.board(List.of(interest("E00001"), interest("E00002")))
				.interest(List.of(dart(1, company, daysAgo(0))));

			assertThat(interest.groups()).extracting(group -> group.etf().ticker(),
				group -> group.updates().getFirst().relatedEtfInfo().etf().ticker(),
				group -> group.updates().getFirst().relatedEtfInfo().weight())
				.containsExactlyInAnyOrder(tuple("E00001", "E00001", new BigDecimal("0.06")),
					tuple("E00002", "E00002", new BigDecimal("0.08")));
			assertThat(fx.board(List.of(interest("E00001"), interest("E00002")))
				.market(List.of(dart(1, company, daysAgo(0)))).getFirst().update().relatedEtfInfo().etf().ticker())
				.isEqualTo("E00002");
		}

		@Test
		@DisplayName("'ETF 변경 소식만 보여요'는 5% 이상 공시 대상 기업이 없는 관심 ETF에만 붙는다")
		void etfChangesOnly() {
			fx.krCompany("000010", "가짜회사");
			fx.holdKr("E00001", "000010", "6").holdKr("E00002", "000010", "4").holdKr("E00002", "999990", "30");

			UpdateInterestResponse interest = fx.board(List.of(interest("E00001"), interest("E00002")))
				.interest(List.of(etf(1, UpdateType.FEE_CHANGE, "E00002", daysAgo(0))));

			assertThat(interest.groups()).singleElement().satisfies(group -> {
				assertThat(group.etf().ticker()).isEqualTo("E00002");
				assertThat(group.etfChangesOnly()).isTrue();
			});
			assertThat(interest.quietEtfs()).singleElement().satisfies(quiet -> {
				assertThat(quiet.etf().ticker()).isEqualTo("E00001");
				assertThat(quiet.etfChangesOnly()).isFalse();
			});
		}

		@Test
		@DisplayName("상장폐지된 관심 ETF는 그 폐지 소식이 7일 안에 있을 때만 나온다")
		void delistedInterestOnlyWithDelisting() {
			List<UpdateInterestEtfRow> etfs = List.of(delistedInterest("E00009"));

			assertThat(fx.board(etfs).interest(List.of(etf(1, UpdateType.DISTRIBUTION, "E00009", daysAgo(0)))))
				.satisfies(interest -> {
					assertThat(interest.hasInterestEtfs()).isTrue();
					assertThat(interest.groups()).isEmpty();
					assertThat(interest.quietEtfs()).isEmpty();
				});
			assertThat(fx.board(etfs).interest(List.of(etf(2, UpdateType.DELISTING, "E00009", daysAgo(6))))
				.groups()).singleElement().satisfies(group -> {
					assertThat(group.updates()).extracting(UpdateListItemResponse::id).containsExactly(2L);
					assertThat(group.etfChangesOnly()).isTrue();
				});
			assertThat(fx.board(etfs).interest(List.of(etf(3, UpdateType.DELISTING, "E00009", daysAgo(7))))
				.groups()).isEmpty();
		}
	}

	@Nested
	@DisplayName("전체 소식")
	class Market {

		@Test
		@DisplayName("분배금과 이름 변경이 없고, 한 주 신규 상장 여러 개는 그 ETF를 모두 담은 한 줄이다")
		void excludesAndGroupsWeek() {
			// 2026-12-17(목) 기준 같은 주: 12-14(월)~12-17
			List<UpdateViewRow> rows = List.of(etf(1, UpdateType.DISTRIBUTION, "E00001", daysAgo(0)),
				etf(2, UpdateType.NAME_CHANGE, "E00001", daysAgo(0)),
				etf(3, UpdateType.LISTING, "E00003", daysAgo(3)), etf(4, UpdateType.LISTING, "E00004", daysAgo(1)),
				etf(5, UpdateType.LISTING, "E00005", daysAgo(4)), etf(6, UpdateType.FEE_CHANGE, "E00001",
					daysAgo(2)));

			List<UpdateMarketRowResponse> market = fx.board(null).market(rows);

			assertThat(market).extracting(UpdateMarketRowResponse::type).containsExactly(
				UpdateMarketRowType.WEEK_GROUP, UpdateMarketRowType.UPDATE, UpdateMarketRowType.WEEK_GROUP);
			UpdateWeekGroupResponse thisWeek = market.getFirst().weekGroup();
			assertThat(thisWeek.weekStart()).isEqualTo(daysAgo(3));
			assertThat(thisWeek.latestPublishedDate()).isEqualTo(daysAgo(1));
			assertThat(thisWeek.etfs()).extracting(UpdateEtfResponse::ticker).containsExactly("E00004", "E00003");
			assertThat(market.get(2).weekGroup().etfs()).extracting(UpdateEtfResponse::ticker)
				.containsExactly("E00005");
		}

		@Test
		@DisplayName("최근 7일 소식만 모두 담는다")
		void recentSevenDays() {
			List<UpdateViewRow> rows = new java.util.ArrayList<>();
			for (int i = 0; i < 25; i++) {
				rows.add(baseRate(i + 1, daysAgo(i % 8)));
			}

			List<UpdateMarketRowResponse> market = fx.board(null).market(rows);

			assertThat(market).hasSize(22);
			assertThat(market).extracting(row -> row.update().publishedDate())
				.allMatch(date -> !date.isBefore(daysAgo(6)));
		}

		@Test
		@DisplayName("발표일 → 발표 시각(없으면 그날 맨 뒤) → ID 순으로 정렬한다")
		void ordering() {
			UpdateCompany us = fx.usCompany("FAKE", "9999901", "Fake Corp");
			fx.hold("E00001", "FAKE", "해외(나스닥)", "10");
			List<UpdateViewRow> rows = List.of(baseRate(1, daysAgo(1)), baseRate(2, daysAgo(1)),
				sec(3, us, "9999901", "8-K 2.02", daysAgo(1), LocalDateTime.of(2026, 12, 16, 0, 0)),
				sec(4, us, "9999901", "8-K 2.02", daysAgo(1), LocalDateTime.of(2026, 12, 15, 23, 0)),
				baseRate(5, daysAgo(0)));

			assertThat(fx.board(null).market(rows)).extracting(row -> row.update().id()).containsExactly(5L, 3L, 4L,
				2L, 1L);
		}

		@Test
		@DisplayName("담은 ETF 수가 0인 기업 공시는 없다")
		void unheldExcluded() {
			UpdateCompany dropped = fx.krCompany("000010", "가짜빠진");

			assertThat(fx.board(null).market(List.of(dart(1, dropped, daysAgo(0))))).isEmpty();
		}

		@Test
		@DisplayName("정정된 공시는 최신 정정본만 있다")
		void latestCorrectionOnly() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");
			fx.holdKr("E00001", "000010", "10");

			List<UpdateMarketRowResponse> market = fx.board(null)
				.market(List.of(superseded(dart(1, company, daysAgo(2))), dart(2, company, daysAgo(1))));

			assertThat(market).extracting(row -> row.update().id()).containsExactly(2L);
		}

		@Test
		@DisplayName("같은 CIK의 두 티커를 담은 ETF는 담은 ETF 수에서 한 번만 센다")
		void sameCikCountedOnce() {
			UpdateCompany classA = fx.usCompany("FAKE-A", "9999901", "Fake Holdings");
			fx.usCompany("FAKE-B", "9999901", "Fake Holdings");
			fx.hold("E00001", "FAKE.A", "해외(뉴욕)", "3").hold("E00001", "FAKE.B", "해외(뉴욕)", "3")
				.hold("E00002", "FAKE.A", "해외(뉴욕)", "6").hold("E00002", "FAKE.B", "해외(뉴욕)", "1");

			UpdateListItemResponse item = fx.board(null).market(List.of(
				sec(1, classA, "9999901", "8-K 2.02", daysAgo(0), LocalDateTime.of(2026, 12, 16, 21, 0))))
				.getFirst().update();

			assertThat(item.relatedEtfInfo().holdingEtfCount()).isEqualTo(2);
		}

		@Test
		@DisplayName("연결표 CIK에 앞의 0이 붙어 있어도 원문 링크의 CIK와 같은 기업으로 센다")
		void zeroPaddedCikStillLinks() {
			UpdateCompany padded = fx.usCompany("FAKE-E", "0009999933", "Fake Padded");
			fx.hold("E00001", "FAKE-E", "해외(뉴욕)", "7");

			List<UpdateMarketRowResponse> market = fx.board(null).market(List.of(
				sec(1, padded, "9999933", "8-K 2.02", daysAgo(0), LocalDateTime.of(2026, 12, 16, 21, 0))));

			assertThat(market).singleElement()
				.satisfies(row -> assertThat(row.update().relatedEtfInfo().holdingEtfCount()).isEqualTo(1));
		}

		@Test
		@DisplayName("티커가 다른 CIK로 바뀐 뒤의 예전 공시는 새 기업에 잇지 않아 목록에서 빠진다")
		void reusedTickerNotLinked() {
			UpdateCompany reused = fx.usCompany("FAKE", "9999902", "New Fake Inc");
			fx.hold("E00001", "FAKE", "해외(나스닥)", "10");
			UpdateViewRow old = sec(1, reused, "0009999901", "8-K 2.02", daysAgo(0),
				LocalDateTime.of(2026, 12, 16, 21, 0));

			assertThat(fx.board(null).market(List.of(old))).isEmpty();
			UpdateDetailResponse detail = fx.board(null).detail(old, null);
			assertThat(detail.title()).isEqualTo("실적 발표 (8-K)");
			assertThat(detail.relatedEtfInfo().holdingEtfCount()).isZero();
			assertThat(detail.nextAction()).isNull();
		}
	}

	@Nested
	@DisplayName("관련 ETF 정보와 다음 행동")
	class Related {

		@Test
		@DisplayName("기업 공시는 회원이면 비중 최대 관심 ETF와 관심 ETF 수, 비회원이면 담은 ETF 수다")
		void companyInfo() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");
			fx.holdKr("E00001", "000010", "6").holdKr("E00002", "000010", "8").holdKr("E00003", "000010", "9");
			UpdateViewRow row = dart(1, company, daysAgo(0));

			RelatedEtfInfoResponse member = fx.board(List.of(interest("E00001"), interest("E00002")))
				.relatedEtfInfo(row);
			assertThat(member.type()).isEqualTo(RelatedEtfInfoType.INTEREST_HOLDING);
			assertThat(member.etf().ticker()).isEqualTo("E00002");
			assertThat(member.weight()).isEqualByComparingTo(new BigDecimal("0.08"));
			assertThat(member.interestEtfCount()).isEqualTo(2);

			RelatedEtfInfoResponse guest = fx.board(null).relatedEtfInfo(row);
			assertThat(guest.type()).isEqualTo(RelatedEtfInfoType.HOLDING_ETF_COUNT);
			assertThat(guest.holdingEtfCount()).isEqualTo(3);
			assertThat(guest.etf()).isNull();
		}

		@Test
		@DisplayName("그 기업을 5% 이상 담은 관심 ETF가 없는 회원은 비회원과 같은 담은 ETF 수다")
		void memberWithoutHolderSeesCount() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");
			fx.holdKr("E00001", "000010", "4").holdKr("E00002", "000010", "8");

			RelatedEtfInfoResponse info = fx.board(List.of(interest("E00001")))
				.relatedEtfInfo(dart(1, company, daysAgo(0)));

			assertThat(info).isEqualTo(fx.board(null).relatedEtfInfo(dart(1, company, daysAgo(0))));
			assertThat(info.holdingEtfCount()).isEqualTo(1);
		}

		@Test
		@DisplayName("ETF 자체 변화는 ETF 이름과 관심 ETF 여부, 기준금리는 관련 ETF 정보가 없다")
		void etfAndBaseRate() {
			UpdateViewRow change = etf(1, UpdateType.FEE_CHANGE, "E00001", daysAgo(0));

			assertThat(fx.board(List.of(interest("E00001"))).relatedEtfInfo(change).isInterestEtf()).isTrue();
			RelatedEtfInfoResponse guest = fx.board(null).relatedEtfInfo(change);
			assertThat(guest.type()).isEqualTo(RelatedEtfInfoType.ETF);
			assertThat(guest.etf().name()).isEqualTo("가짜ETFE00001");
			assertThat(guest.isInterestEtf()).isFalse();
			assertThat(fx.board(null).relatedEtfInfo(baseRate(2, daysAgo(0)))).isNull();
		}

		@Test
		@DisplayName("더 많이 담은 상장폐지 관심 ETF보다 상장 중인 관심 ETF를 잇는다")
		void listedInterestOverDelisted() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");
			// 상장폐지 ETF(E00009)의 구성종목은 조회 SQL이 읽지 않는다
			fx.holdKr("E00001", "000010", "6");
			UpdateBoard board = fx.board(List.of(delistedInterest("E00009"), interest("E00001")));
			UpdateViewRow row = dart(1, company, daysAgo(0));

			assertThat(board.relatedEtfInfo(row).etf().ticker()).isEqualTo("E00001");
			assertThat(board.relatedEtfInfo(row).interestEtfCount()).isEqualTo(1);
			assertThat(board.nextAction(row).etf().ticker()).isEqualTo("E00001");
			assertThat(board.headline(List.of(row)).update().id()).isEqualTo(1);
		}

		@Test
		@DisplayName("관심 ETF로 잇지 못하면 상장 중인 ETF 중 그 기업을 가장 많이 담은 ETF의 구성 보기다")
		void heaviestListedHolder() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");
			fx.holdKr("E00001", "000010", "6").holdKr("E00002", "000010", "12").holdKr("E00003", "000010", "12");

			UpdateNextActionResponse action = fx.board(null).nextAction(dart(1, company, daysAgo(0)));

			assertThat(action.type()).isEqualTo(UpdateNextActionType.ETF_HOLDINGS);
			assertThat(action.etf().ticker()).isEqualTo("E00002");
		}

		@Test
		@DisplayName("ETF 변화는 ETF 상세, 상장폐지는 정리 절차 안내, 기준금리는 개념 설명이다")
		void nextActionsByType() {
			assertThat(fx.board(null).nextAction(etf(1, UpdateType.FEE_CHANGE, "E00001", daysAgo(0))).type())
				.isEqualTo(UpdateNextActionType.ETF_DETAIL);
			assertThat(fx.board(null).nextAction(etf(2, UpdateType.DELISTING, "E00001", daysAgo(0))).type())
				.isEqualTo(UpdateNextActionType.DELISTING_GUIDE);
			assertThat(fx.board(null).nextAction(baseRate(3, daysAgo(0))))
				.isEqualTo(new UpdateNextActionResponse(UpdateNextActionType.BASE_RATE_CONCEPT, null));
		}
	}

	@Nested
	@DisplayName("소식 상세")
	class Detail {

		@Test
		@DisplayName("담은 ETF 수가 0인 기업 공시도 상세는 열리고 다음 행동이 없다")
		void unheldDetail() {
			UpdateCompany dropped = fx.krCompany("000010", "가짜빠진");

			UpdateDetailResponse detail = fx.board(null).detail(dart(1, dropped, daysAgo(30)), null);

			assertThat(detail.relatedEtfInfo().type()).isEqualTo(RelatedEtfInfoType.HOLDING_ETF_COUNT);
			assertThat(detail.relatedEtfInfo().holdingEtfCount()).isZero();
			assertThat(detail.nextAction()).isNull();
			assertThat(detail.explanation()).isNotNull();
		}

		@Test
		@DisplayName("보관 기간 90일째는 해설이 있고 91일째는 해설·관련 ETF 정보·다음 행동 없이 제목·발표일·원문 링크만 있다")
		void expired() {
			UpdateViewRow day90 = baseRate(1, daysAgo(90));
			UpdateViewRow day91 = baseRate(2, daysAgo(91));

			assertThat(fx.board(null).detail(day90, null).expired()).isFalse();
			UpdateDetailResponse detail = fx.board(null).detail(day91, null);
			assertThat(detail.expired()).isTrue();
			assertThat(detail.fallback()).isFalse();
			assertThat(detail.explanation()).isNull();
			assertThat(detail.nextAction()).isNull();
			assertThat(detail.title()).isNotBlank();
			assertThat(detail.sourceUrl()).isNotBlank();
			assertThat(detail.publishedDate()).isEqualTo(daysAgo(91));
		}

		@Test
		@DisplayName("해설에 실패한 소식은 배지·해설·다음 행동 없이 관련 ETF 정보와 기본 문구 표시만 있다")
		void fallbackDetail() {
			UpdateDetailResponse detail = fx.board(null)
				.detail(fallback(etf(1, UpdateType.FEE_CHANGE, "E00001", daysAgo(0))), null);

			assertThat(detail.fallback()).isTrue();
			assertThat(detail.aiExplained()).isFalse();
			assertThat(detail.explanation()).isNull();
			assertThat(detail.nextAction()).isNull();
			assertThat(detail.relatedEtfInfo()).isNotNull();
		}

		@Test
		@DisplayName("원 공시 상세는 최신 정정본 ID를 준다")
		void correctedBy() {
			UpdateCompany company = fx.krCompany("000010", "가짜회사");

			UpdateDetailResponse detail = fx.board(null).detail(superseded(dart(1, company, daysAgo(2))), 7L);

			assertThat(detail.correctedBy()).isEqualTo(7L);
		}

		@Test
		@DisplayName("SEC 발표 시각은 한국 시각 오프셋으로 주고, AI 정리는 LLM 해설에만 붙는다")
		void secTimeAndAiBadge() {
			UpdateCompany us = fx.usCompany("FAKE", "9999901", "Fake Corp");

			UpdateDetailResponse detail = fx.board(null).detail(
				sec(1, us, "9999901", "8-K 2.02, 9.01", daysAgo(0), LocalDateTime.of(2026, 12, 16, 21, 30)), null);

			assertThat(detail.publishedAt()).hasToString("2026-12-17T06:30+09:00");
			assertThat(detail.aiExplained()).isTrue();
			assertThat(fx.board(null).detail(baseRate(2, daysAgo(0)), null).aiExplained()).isFalse();
		}
	}
}
