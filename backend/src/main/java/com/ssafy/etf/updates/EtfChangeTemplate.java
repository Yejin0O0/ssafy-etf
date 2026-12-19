package com.ssafy.etf.updates;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * ETF 자체 변화 소식의 제목·템플릿 해설·템플릿 값 (updates-content.md 3절, ERD 9절 {@code update_item}). LLM을 쓰지 않는다.
 * <ul>
 *   <li>출처 키는 {@code {유형}:{종목코드}:{기준일}}이다. 기준일은 목표 거래일, 분배금은 지급기준일, 상장폐지는 감지일이다.</li>
 *   <li>발표일은 목표 거래일이고 상장폐지만 감지일이다(UPD-07 보충 '발표일').</li>
 *   <li>원문 링크는 서비스의 ETF 상세 경로다(UPD-05 보충 '원문 근거와 출처').</li>
 *   <li>값이 없는 항목은 문장을 통째로 뺀다.</li>
 * </ul>
 */
final class EtfChangeTemplate {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	/** 보수 JSON({@code etf_fee_change})에서 총보수 밖의 항목과 화면 이름. 세부 보수({@code components})는 키 이름 그대로 쓴다 */
	private static final Map<String, String> FEE_ITEMS = Map.of("ter", "합성총보수", "trading_cost", "매매비용");

	private EtfChangeTemplate() {
		// 인스턴스를 만들지 않는다
	}

	static TemplateUpdate feeChange(EtfChangeRows.FeeChange row, LocalDate baseDate) {
		JsonNode before = JSON.readTree(row.beforeValue());
		JsonNode after = JSON.readTree(row.afterValue());
		BigDecimal beforeTotal = decimal(before.get("total_fee"));
		BigDecimal afterTotal = decimal(after.get("total_fee"));
		String name = row.name();
		List<TemplateExplanation.Item> items = new ArrayList<>();
		changedFeeItems(before, after).forEach((label, values) -> items.add(TemplateExplanation.Item
			.of(label + ": " + percent(values[0]) + "% → " + percent(values[1]) + "%")));
		String summary;
		if (beforeTotal == null || afterTotal == null) {
			// 값이 빠진 것을 '바뀌었다'는 숫자 문장으로 쓰지 않는다(updates-content.md 3절)
			summary = name + "의 보수 정보가 바뀌었어요.";
			if (beforeTotal != null) {
				items.add(TemplateExplanation.Item.of("총보수: 연 " + percent(beforeTotal) + "%(이전)"));
			}
			if (afterTotal != null) {
				items.add(TemplateExplanation.Item.of("총보수: 연 " + percent(afterTotal) + "%(이후)"));
			}
		} else if (beforeTotal.compareTo(afterTotal) != 0) {
			summary = name + "의 총보수가 연 " + percent(beforeTotal) + "%에서 연 " + percent(afterTotal) + "%로 바뀌었어요.";
		} else {
			summary = name + "의 보수 항목이 바뀌었어요. 총보수는 연 " + percent(afterTotal) + "%로 그대로예요.";
		}
		ObjectNode payload = JSON.createObjectNode();
		payload.set("before", before);
		payload.set("after", after);
		return update(UpdateType.FEE_CHANGE, row.ticker(), baseDate, baseDate, name + " 보수 변경", payload,
			new TemplateExplanation(summary, items, List.of()));
	}

	static TemplateUpdate indexChange(String ticker, String name, String before, String after, LocalDate baseDate) {
		String summary = name + KoreanParticle.subject(name) + " 따라가는 지수가 '" + before + "'에서 '" + after + "'"
			+ KoreanParticle.direction(after) + " 바뀌었어요.";
		return update(UpdateType.INDEX_CHANGE, ticker, baseDate, baseDate, name + " 기초지수 변경",
			beforeAfter(before, after), new TemplateExplanation(summary, List.of(), List.of()));
	}

	static TemplateUpdate nameChange(String ticker, String before, String after, LocalDate baseDate) {
		String summary = "'" + before + "'의 이름이 '" + after + "'" + KoreanParticle.direction(after) + " 바뀌었어요.";
		return update(UpdateType.NAME_CHANGE, ticker, baseDate, baseDate, after + " 이름 변경",
			beforeAfter(before, after), new TemplateExplanation(summary, List.of(), List.of()));
	}

	static TemplateUpdate distribution(EtfChangeRows.Distribution row, LocalDate baseDate) {
		String amount = won(row.amountPerShare());
		String summary = row.name() + KoreanParticle.subject(row.name()) + " 1주당 분배금 " + amount + "원을 정했어요.";
		List<TemplateExplanation.Item> items = new ArrayList<>();
		items.add(TemplateExplanation.Item.of("지급기준일: " + date(row.recordDate())));
		if (row.payDate() != null) {
			items.add(TemplateExplanation.Item.of("지급일: " + date(row.payDate())));
		}
		ObjectNode payload = JSON.createObjectNode();
		payload.put("recordDate", row.recordDate().toString());
		payload.put("payDate", row.payDate() == null ? null : row.payDate().toString());
		payload.put("amountPerShare", row.amountPerShare());
		return update(UpdateType.DISTRIBUTION, row.ticker(), row.recordDate(), baseDate,
			row.name() + " 분배금 " + amount + "원", payload, new TemplateExplanation(summary, items, List.of()));
	}

	static TemplateUpdate listing(EtfChangeRows.Listing row, LocalDate baseDate) {
		String subject = row.name() + KoreanParticle.subject(row.name());
		String summary = row.listedDate() == null
			? subject + " 새로 상장했어요."
			: subject + " " + date(row.listedDate()) + "에 새로 상장했어요.";
		ObjectNode payload = JSON.createObjectNode();
		payload.put("listedDate", row.listedDate() == null ? null : row.listedDate().toString());
		return update(UpdateType.LISTING, row.ticker(), baseDate, baseDate, row.name() + " 신규 상장", payload,
			new TemplateExplanation(summary, List.of(), List.of()));
	}

	static TemplateUpdate delisting(EtfChangeRows.Delisting row) {
		String summary = row.name() + KoreanParticle.subject(row.name()) + " 상장폐지됐어요.";
		List<TemplateExplanation.Item> items = new ArrayList<>();
		items.add(TemplateExplanation.Item.of("폐지 감지일: " + date(row.detectedOn())));
		if (row.delistedOn() != null) {
			items.add(TemplateExplanation.Item.of("상장폐지일: " + date(row.delistedOn())));
		}
		ObjectNode payload = JSON.createObjectNode();
		payload.put("detectedOn", row.detectedOn().toString());
		payload.put("delistedOn", row.delistedOn() == null ? null : row.delistedOn().toString());
		return update(UpdateType.DELISTING, row.ticker(), row.detectedOn(), row.detectedOn(), row.name() + " 상장폐지",
			payload, new TemplateExplanation(summary, items, List.of()));
	}

	/** 'YYYY년 M월 D일' */
	static String date(LocalDate date) {
		return date.getYear() + "년 " + date.getMonthValue() + "월 " + date.getDayOfMonth() + "일";
	}

	/** 원본 퍼센트 값을 그대로 쓰고 뒤의 0만 뗀다(0.450000 → 0.45) */
	static String percent(BigDecimal value) {
		return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
	}

	private static String won(BigDecimal amount) {
		return new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.KOREA)).format(amount);
	}

	/** 총보수 밖에서 이전·이후 값이 모두 있고 서로 다른 항목. 값 배열은 [이전, 이후]다 */
	private static Map<String, BigDecimal[]> changedFeeItems(JsonNode before, JsonNode after) {
		Map<String, BigDecimal[]> changed = new LinkedHashMap<>();
		for (String key : List.of("ter", "trading_cost")) {
			putIfChanged(changed, FEE_ITEMS.get(key), decimal(before.get(key)), decimal(after.get(key)));
		}
		JsonNode beforeComponents = before.get("components");
		JsonNode afterComponents = after.get("components");
		if (afterComponents != null && afterComponents.isObject()) {
			for (Map.Entry<String, JsonNode> entry : afterComponents.properties()) {
				BigDecimal previous = beforeComponents != null && beforeComponents.isObject()
					? decimal(beforeComponents.get(entry.getKey()))
					: null;
				putIfChanged(changed, entry.getKey(), previous, decimal(entry.getValue()));
			}
		}
		return changed;
	}

	private static void putIfChanged(Map<String, BigDecimal[]> changed, String label, BigDecimal before,
		BigDecimal after) {
		if (before != null && after != null && before.compareTo(after) != 0) {
			changed.put(label, new BigDecimal[] {before, after});
		}
	}

	private static BigDecimal decimal(JsonNode node) {
		if (node == null || node.isNull()) {
			return null;
		}
		return node.isNumber() ? node.decimalValue() : new BigDecimal(node.asString());
	}

	private static ObjectNode beforeAfter(String before, String after) {
		ObjectNode payload = JSON.createObjectNode();
		payload.put("before", before);
		payload.put("after", after);
		return payload;
	}

	private static TemplateUpdate update(UpdateType type, String ticker, LocalDate keyDate, LocalDate publishedDate,
		String title, ObjectNode payload, TemplateExplanation explanation) {
		NewUpdateItem item = new NewUpdateItem(UpdateSource.ETF, type.name() + ":" + ticker + ":" + keyDate, type,
			title, publishedDate, null, "/etf/" + ticker, UpdateTargetKind.ETF, null, ticker, null, false,
			JSON.writeValueAsString(payload), UpdateStatus.EXPLAINED);
		return new TemplateUpdate(item, explanation);
	}
}
