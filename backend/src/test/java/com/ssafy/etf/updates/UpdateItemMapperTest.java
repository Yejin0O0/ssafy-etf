package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

import com.ssafy.etf.support.DbTest;

/**
 * 소식 원본·원문 발췌·출처 상태 SQL (ERD 9절, Issue #346). 기업과 공시는 가짜 값이다.
 */
@DbTest
class UpdateItemMapperTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2097, 1, 5, 0, 0);
	private static final LocalDate DAY = LocalDate.of(2097, 1, 5);

	@Autowired
	private UpdateItemMapper itemMapper;
	@Autowired
	private UpdateCompanyMapper companyMapper;
	@Autowired
	private UpdateSourceStateMapper stateMapper;

	private long companyId;

	@BeforeEach
	void setUp() {
		companyMapper.upsertAll(List.of(new UpdateCompanyEntry(CompanyMarket.KR, "900000", "99000001", null, "가")),
			NOW);
		companyId = companyMapper.findByMarket(CompanyMarket.KR).getFirst().id();
	}

	@Test
	@DisplayName("같은 출처·출처 키의 소식은 두 번 넣지 못한다")
	void rejectsDuplicate() {
		itemMapper.insert(item("29970105000001", "주요사항보고서(유상증자결정)", null, false), NOW);

		assertThat(itemMapper.exists(UpdateSource.DART, "29970105000001")).isTrue();
		assertThatThrownBy(() -> itemMapper.insert(item("29970105000001", "x", null, false), NOW))
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("원문 발췌를 소식 ID로 넣고, 정정 잇기 후보는 그 기업의 그 발표일 DART 소식이다")
	void sourceTextAndCorrectionCandidates() {
		itemMapper.insert(item("29970105000001", "주요사항보고서(유상증자결정)", null, false), NOW);
		long originalId = itemMapper.findId(UpdateSource.DART, "29970105000001");
		itemMapper.insertSourceText(originalId, "1. 가짜 | 100", "a".repeat(64), NOW);
		itemMapper.insert(item("29970106000001", "[기재정정]주요사항보고서(유상증자결정)", originalId, true), NOW);

		assertThat(itemMapper.findDartItemsOn(companyId, DAY)).containsExactly(
			new UpdateItemRef(originalId, "주요사항보고서(유상증자결정)", false),
			new UpdateItemRef(originalId + 1, "[기재정정]주요사항보고서(유상증자결정)", true));
		assertThat(itemMapper.findDartItemsOn(companyId, DAY.plusDays(1))).isEmpty();
	}

	@Test
	@DisplayName("출처 상태는 출처마다 한 행이고 다시 쓰면 바뀐다")
	void upsertsSourceState() {
		assertThat(stateMapper.find(UpdateSource.DART)).isNull();

		stateMapper.upsert(UpdateSource.DART, NOW, DAY);
		stateMapper.upsert(UpdateSource.DART, NOW.plusHours(5), DAY.plusDays(1));

		assertThat(stateMapper.find(UpdateSource.DART)).isEqualTo(
			new UpdateSourceState(UpdateSource.DART, NOW.plusHours(5), DAY.plusDays(1)));
	}

	private NewUpdateItem item(String receiptNo, String title, Long corrects, boolean correction) {
		return new NewUpdateItem(UpdateSource.DART, receiptNo, UpdateType.RIGHTS_OFFERING, title, DAY, null,
			"https://dart.fss.or.kr/dsaf001/main.do?rcpNo=" + receiptNo, companyId, corrects, correction,
			UpdateStatus.COLLECTED);
	}
}
