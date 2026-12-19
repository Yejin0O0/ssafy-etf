package com.ssafy.etf.updates;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 소식의 화면용 제목 (updates-content.md 4절). 기업 공시는 저장된 제목이 원래 값이라(DART 보고서명, SEC {@code 8-K 2.02, 9.01}) 회사명과 유형
 * 이름으로 만든다. ETF 자체 변화와 기준금리는 저장된 템플릿 제목을 그대로 쓴다.
 */
final class UpdateTitle {

	private static final String CORRECTION = " (정정)";
	/** 여러 항목이면 이 순서로 앞의 하나를 쓴다 */
	private static final List<String> SEC_ITEM_ORDER = List.of("2.02", "2.01", "1.03");
	private static final Map<String, String> SEC_ITEM_NAMES = Map.of(
		"2.02", "실적 발표",
		"2.01", "인수·처분 완료",
		"1.03", "파산·법정관리");
	private static final Map<UpdateType, String> SEC_TYPE_ITEMS = Map.of(
		UpdateType.SEC_EARNINGS, "2.02",
		UpdateType.SEC_ACQUISITION, "2.01",
		UpdateType.SEC_BANKRUPTCY, "1.03");

	private UpdateTitle() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * @param companyName 소식이 이어지는 기업 이름. 기업과 잇지 못한 공시(티커가 다른 CIK로 바뀐 경우)는 {@code null}이고 회사명을 빼고 만든다
	 */
	static String of(UpdateViewRow row, String companyName) {
		return switch (row.source()) {
			case DART -> prefix(companyName) + DartReportType.normalizedName(row.title()) + correction(row);
			case SEC -> prefix(companyName) + secItemName(row) + " (8-K)" + correction(row);
			case ETF, BOK -> row.title();
		};
	}

	private static String prefix(String companyName) {
		return companyName == null || companyName.isBlank() ? "" : companyName.strip() + " ";
	}

	private static String correction(UpdateViewRow row) {
		return row.isCorrection() ? CORRECTION : "";
	}

	/** 저장된 제목 {@code <form> <items>}의 항목에서 고른다. 읽지 못하면 유형으로 고른다 */
	private static String secItemName(UpdateViewRow row) {
		List<String> items = secItems(row.title());
		String item = SEC_ITEM_ORDER.stream().filter(items::contains).findFirst()
			.or(() -> Optional.ofNullable(SEC_TYPE_ITEMS.get(row.updateType())))
			.orElse("2.02");
		return SEC_ITEM_NAMES.get(item);
	}

	private static List<String> secItems(String title) {
		int space = title.indexOf(' ');
		if (space < 0) {
			return List.of();
		}
		return List.of(title.substring(space + 1).split("\\s*,\\s*")).stream().map(String::strip).toList();
	}
}
