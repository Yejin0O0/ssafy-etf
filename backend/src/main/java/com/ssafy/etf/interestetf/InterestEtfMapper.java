package com.ssafy.etf.interestetf;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 관심 ETF 테이블. SQL은 {@code mapper/InterestEtfMapper.xml}에 있다.
 */
@Mapper
public interface InterestEtfMapper {

	/** 회원 행을 트랜잭션이 끝날 때까지 잠근다. 회원이 없으면 {@code false} */
	boolean lockMember(long memberId);

	boolean existsEtf(String ticker);

	Optional<LocalDateTime> findAddedAt(
		@Param("memberId")
		long memberId,
		@Param("ticker")
		String ticker);

	/** 회원의 관심 ETF 종목코드. 상장폐지 ETF도 포함한다 (MVP-L04) */
	List<String> findTickers(long memberId);

	/** READ COMMITTED에서 최신 커밋 상태로 센다 */
	int countByMember(long memberId);

	void insert(
		@Param("memberId")
		long memberId,
		@Param("ticker")
		String ticker,
		@Param("addedAt")
		LocalDateTime addedAt);

	void delete(
		@Param("memberId")
		long memberId,
		@Param("ticker")
		String ticker);
}
