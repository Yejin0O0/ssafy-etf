package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 상세 분배금 지급 내역 한 건 (MVP-D06). {@code etf_distribution} 행이고 금액은 원 단위다.
 * <p>
 * MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 */
public record EtfDistributionPayment(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "지급기준일") LocalDate recordDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "실지급일") LocalDate payDate,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) BigDecimal amountPerShare) {
}
