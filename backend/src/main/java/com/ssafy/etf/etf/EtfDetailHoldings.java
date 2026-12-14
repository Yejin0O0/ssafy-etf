package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 구성종목 영역 (MVP-D03·D07). ETFro가 공개한 구성종목을 순위순으로 모두 담는다(상위 10개로 자르는 일은 화면이 한다).
 * 공개된 목록이 전체 종목이라는 뜻은 아니다. 구성종목이 없거나 상장폐지 ETF면 {@code items}는 빈 목록이다.
 * {@code baseDate}는 구성 기준일이고, {@code delayed}는 그 종목의 ETFro 마지막 성공 수집일이 기대 기준일보다 1거래일 이상 늦은지다
 * (운용사 공시가 늦어 구성 기준일이 오래된 것은 지연이 아니다).
 */
public record EtfDetailHoldings(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "공개된 구성종목, 순위순") List<EtfDetailHolding> items,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "구성 기준일") LocalDate baseDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED) EtfDataSource source,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "ETFro 수집 지연") boolean delayed) {
}
