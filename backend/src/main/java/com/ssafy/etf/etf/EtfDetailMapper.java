package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;

/** ETF 상세 조회. SQL은 {@code mapper/EtfDetailMapper.xml}에 있다. 상장폐지 ETF도 읽는다. */
@Mapper
interface EtfDetailMapper {

	/** 종목코드가 대소문자까지 같은 ETF. 없으면 {@code null} */
	EtfDetailRow findByTicker(String ticker);

	LocalDate findPublishedBaseDate();

	/** ETF의 구성종목 전체를 순위순으로. 행이 없으면 빈 목록 */
	List<EtfDetailHoldingRow> findHoldings(String ticker);
}
