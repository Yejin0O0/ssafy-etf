package com.ssafy.etf.evaluation;

import java.time.LocalDateTime;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * ETF 평가 테이블. SQL은 {@code mapper/EtfRatingMapper.xml}에 있다.
 */
@Mapper
interface EtfRatingMapper {

	/** 종목코드가 대소문자까지 같은 ETF의 상장 상태({@code LISTED}·{@code DELISTED}). 없으면 {@code null} */
	String findListingStatus(String ticker);

	/** 회원 행을 트랜잭션이 끝날 때까지 잠근다. 같은 회원의 평가 요청을 한 번에 하나씩 처리한다. 회원이 없으면 {@code false} */
	boolean lockMember(long memberId);

	/** 실제 평가 개수. 평가가 없으면 0과 0이다 */
	EtfRatingCountRow countRatings(String ticker);

	/** 시연용 예시 평가 개수. 행이 없으면 비어 있다 */
	Optional<EtfRatingCountRow> findDemoCounts(String ticker);

	Optional<EtfRating> findRating(
		@Param("memberId")
		long memberId,
		@Param("ticker")
		String ticker);

	/** 없으면 넣고, 있으면 값이 바뀔 때만 마지막 변경 시각을 바꾼다 */
	void upsert(
		@Param("memberId")
		long memberId,
		@Param("ticker")
		String ticker,
		@Param("rating")
		EtfRating rating,
		@Param("now")
		LocalDateTime now);

	void delete(
		@Param("memberId")
		long memberId,
		@Param("ticker")
		String ticker);
}
