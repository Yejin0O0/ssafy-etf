package com.ssafy.etf.updates;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

/**
 * 대상 판정에 쓰는 공개된 구성종목을 읽는다. 단순 조회라 ETF 데이터 테이블을 직접 읽는다(BE 컨벤션 5절).
 * SQL은 {@code UpdateHoldingMapper.xml}에 있다.
 */
@Mapper
public interface UpdateHoldingMapper {

	/** 상장 중인 ETF의 현금·파생이 아닌 구성종목 */
	List<UpdateHoldingRow> findListedHoldings();

	/** 국내 ETF 종목코드 전체(상장폐지 포함). ETF가 담은 ETF를 거른다 */
	List<String> findEtfTickers();
}
