package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;

/**
 * 출처 상태를 메모리에 둔 가짜 Mapper.
 */
class FakeUpdateSourceStateMapper implements UpdateSourceStateMapper {

	final Map<UpdateSource, UpdateSourceState> rows = new EnumMap<>(UpdateSource.class);

	@Override
	public UpdateSourceState find(UpdateSource source) {
		return rows.get(source);
	}

	@Override
	public void upsert(UpdateSource source, LocalDateTime lastSuccessAt, LocalDate lastSuccessDate) {
		rows.put(source, new UpdateSourceState(source, lastSuccessAt, lastSuccessDate));
	}
}
