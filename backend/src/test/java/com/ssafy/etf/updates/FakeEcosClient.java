package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * ECOS 기준금리 일별 값을 메모리에 둔 가짜 클라이언트. 실제 응답 모양({@code StatisticSearch.row})으로 돌려준다. 값은 가짜다.
 */
class FakeEcosClient implements EcosClient {

	final TreeMap<LocalDate, String> rates = new TreeMap<>();
	final List<LocalDate[]> calls = new ArrayList<>();
	RuntimeException failure;

	/** from부터 to까지 날마다 같은 값을 둔다 */
	void fill(LocalDate from, LocalDate to, String value) {
		for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
			rates.put(day, value);
		}
	}

	@Override
	public String baseRates(LocalDate from, LocalDate to) {
		calls.add(new LocalDate[] {from, to});
		if (failure != null) {
			throw failure;
		}
		Map<LocalDate, String> range = rates.subMap(from, true, to, true);
		if (range.isEmpty()) {
			return "{\"RESULT\":{\"CODE\":\"INFO-200\",\"MESSAGE\":\"해당하는 데이터가 없습니다.\"}}";
		}
		String rows = range.entrySet().stream()
			.map(entry -> "{\"STAT_CODE\":\"722Y001\",\"ITEM_CODE1\":\"0101000\",\"UNIT_NAME\":\"연%\",\"TIME\":\""
				+ entry.getKey().toString().replace("-", "") + "\",\"DATA_VALUE\":\"" + entry.getValue() + "\"}")
			.collect(Collectors.joining(","));
		return "{\"StatisticSearch\":{\"list_total_count\":" + range.size() + ",\"row\":[" + rows + "]}}";
	}
}
