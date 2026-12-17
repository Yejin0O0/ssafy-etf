package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 일반 목록과 공개 기준일 조회. SQL은 {@code mapper/EtfListMapper.xml}에 있다. 상장폐지 ETF는 읽지 않는다. */
@Mapper
public interface EtfListMapper {

	/**
	 * @param matches 검색어와 맞은 ETF. {@code null}이면 좁히지 않는다. 비어 있으면 안 된다
	 */
	List<EtfListRow> findPage(
		@Param("sort")
		EtfListSort sort,
		@Param("offset")
		long offset,
		@Param("limit")
		int limit,
		@Param("matches")
		List<EtfSearchMatch> matches);

	long countListed();

	/**
	 * 검색 결과 중 지금 상장 ETF 수. 검색은 목록 트랜잭션 밖에서 하므로 그사이 상장폐지된 ETF를 뺀다
	 *
	 * @param matches 비어 있으면 안 된다
	 */
	long countListedIn(
		@Param("matches")
		List<EtfSearchMatch> matches);

	/** 이 종목코드의 상장 ETF가 있으면 true. 그 행을 트랜잭션이 끝날 때까지 공유 잠금한다 */
	boolean lockListed(String ticker);

	/** 검색어와 비교할 상장 ETF 전체의 종목코드·종목명 */
	List<EtfSearchTarget> findListedSearchTargets();

	LocalDate findPublishedBaseDate();

	/** 자연어 검색으로 좁힐 상장 ETF 전체의 분류·정렬 값 (MVP-L10) */
	List<SemanticSearchTargetRow> findSemanticSearchTargets();

	/** 상장 ETF의 운용사 이름. 자연어 검색의 운용사 조건 허용값이다 */
	List<String> findListedIssuers();
}
