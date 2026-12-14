package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * ETFro 종목 응답에서 읽은 보수·구성종목·분배금(field-mapping.md ETFro·구성종목·분배금 절). 없는 값은 {@code null}이고, 비율은 원본 퍼센트 값
 * 그대로다.
 *
 * @param code 응답 종목코드({@code code})
 * @param asOf ETFro 기준일({@code as_of})
 * @param holdingsAsOf 구성 기준일({@code holdings.as_of})
 * @param fee 보수({@code fees_pct})
 * @param itemsShape 전체 구성종목({@code holdings.items})이 있었는지
 * @param topShape 상위 구성종목({@code holdings.top})이 있었는지
 * @param holdings 전체 구성종목. 순위({@code holding_rank}) 순
 * @param topHoldings 상위 10종목 스냅샷. 순위가 있는 행만 순위 순으로 최대 10개
 * @param distributions 분배금 최근 이력. 지급기준일이 없는 행은 뺀다
 */
public record EtfroProductDetail(String code, LocalDate asOf, LocalDate holdingsAsOf, Fee fee,
	ListShape itemsShape, ListShape topShape, List<Holding> holdings, List<TopHolding> topHoldings,
	List<Distribution> distributions) {

	/** 원본 배열이 있었는지. 빈 배열과 필드 없음은 둘 다 구성종목 없음(미확인)으로 저장하고 종목 수만 따로 센다 */
	public enum ListShape {
		PRESENT,
		EMPTY,
		MISSING
	}

	/**
	 * @param components 세부 보수 항목 이름과 값(퍼센트). 항목이 없으면 {@code null}
	 */
	public record Fee(BigDecimal totalFee, BigDecimal ter, BigDecimal tradingCost, Map<String, BigDecimal> components) {
	}

	/**
	 * @param rank 저장 순위. ETFro 순위가 없는 행은 순위가 있는 행 뒤에 원래 순서대로 붙인다
	 * @param cashOrDerivative 현금·파생 행. 순위가 없는 행도 여기에 넣는다(상위 구성·임베딩 입력에서 뺀다)
	 */
	public record Holding(int rank, String name, String nameKo, String symbol, String code, String market,
		BigDecimal weight, BigDecimal evaluationAmount, BigDecimal unitPerCu, boolean cashOrDerivative) {
	}

	public record TopHolding(int rank, String name, String code, BigDecimal weight) {
	}

	/**
	 * @param recordDate 지급기준일({@code payment_ymd})
	 * @param payDate 실지급일({@code actual_ymd})
	 * @param amountPerShare 주당 분배금(원, {@code distribution})
	 */
	public record Distribution(LocalDate recordDate, LocalDate payDate, BigDecimal amountPerShare) {
	}
}
