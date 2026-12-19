package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 출처별 마지막 성공 수집({@code update_source_state}).
 *
 * @param lastSuccessAt UTC
 * @param lastSuccessDate 그 실행에서 받은 마지막 날짜(한국 날짜)
 */
public record UpdateSourceState(UpdateSource source, LocalDateTime lastSuccessAt, LocalDate lastSuccessDate) {
}
