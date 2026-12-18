package com.ssafy.etf.updates;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DART 보고서명으로 받는 유형과 정정을 판정한다 (UPD-07 보충 '받는 유형'). 보고서명 앞 {@code [말머리]}와 뒤 공백을 떼고 비교한다.
 * 이름이 정확히 같아야 하므로 자회사·종속회사 주요경영사항 공시와 합병등종료보고서는 받지 않는다.
 */
public final class DartReportType {

	private static final Pattern PREFIXES = Pattern.compile("^((?:\\[[^\\]]*\\])*)");
	private static final Map<String, UpdateType> EXACT = Map.of(
		"영업(잠정)실적(공정공시)", UpdateType.EARNINGS,
		"연결재무제표기준영업(잠정)실적(공정공시)", UpdateType.EARNINGS,
		"주요사항보고서(유상증자결정)", UpdateType.RIGHTS_OFFERING,
		"주요사항보고서(회사합병결정)", UpdateType.MERGER_SPLIT,
		"주요사항보고서(회사분할결정)", UpdateType.MERGER_SPLIT,
		"매매거래정지및정지해제(중요내용공시)", UpdateType.TRADING_HALT);
	/** 이 이름으로 시작하면 매매거래정지·상장폐지다. 상장폐지결정은 2026-12-19 실측으로 더했다(updates-sources.md 2절) */
	private static final String[] TRADING_HALT_PREFIXES = {"주권매매거래정지", "상장폐지결정"};
	private static final String[] CORRECTION_MARKS = {"[기재정정]", "[첨부정정]", "[첨부추가]"};

	private DartReportType() {
		// 인스턴스를 만들지 않는다
	}

	public static Optional<UpdateType> classify(String reportName) {
		String name = normalizedName(reportName);
		UpdateType exact = EXACT.get(name);
		if (exact != null) {
			return Optional.of(exact);
		}
		for (String prefix : TRADING_HALT_PREFIXES) {
			if (name.startsWith(prefix)) {
				return Optional.of(UpdateType.TRADING_HALT);
			}
		}
		return Optional.empty();
	}

	public static boolean isCorrection(String reportName) {
		String prefixes = prefixes(reportName);
		for (String mark : CORRECTION_MARKS) {
			if (prefixes.contains(mark)) {
				return true;
			}
		}
		return false;
	}

	/** 앞 말머리와 앞뒤 공백을 뗀 보고서명 */
	public static String normalizedName(String reportName) {
		String trimmed = reportName.strip();
		return trimmed.substring(prefixes(trimmed).length()).strip();
	}

	private static String prefixes(String reportName) {
		Matcher matcher = PREFIXES.matcher(reportName.strip());
		return matcher.find() ? matcher.group(1) : "";
	}
}
