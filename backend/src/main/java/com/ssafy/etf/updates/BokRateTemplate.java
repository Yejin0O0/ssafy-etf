package com.ssafy.etf.updates;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 기준금리 소식의 제목·템플릿 해설·템플릿 값 (updates-content.md 2절, ERD 9절). 금리는 연 % 값을 소수 둘째 자리까지 그대로 쓴다. 금리가 바뀐 뒤 무슨 일이
 * 생기는지는 쓰지 않는다.
 */
final class BokRateTemplate {

	/** 결정문 링크가 없을 때 쓰는 한국은행 기준금리 추이 페이지(UPD-05 보충 '원문 근거와 출처') */
	static final String BASE_RATE_PAGE = "https://www.bok.or.kr/portal/singl/baseRate/list.do?dataSeCd=01&menuNo=200643";

	/** 용어 풀이. 다음 행동의 기준금리 개념 설명과 같다(updates-content.md 2절) */
	static final TemplateExplanation.Term BASE_RATE_TERM = new TemplateExplanation.Term("기준금리",
		"한국은행이 정하는 금리예요. 은행의 예금·대출 금리나 채권 금리가 이 금리를 기준으로 움직이는 경우가 많아요.");

	private static final JsonMapper JSON = JsonMapper.builder().build();

	/** 결정({@code payload.decision}) */
	enum Decision {
		RAISE,
		CUT,
		HOLD
	}

	private BokRateTemplate() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * @param statementUrl 결정문 링크. 없으면 기준금리 추이 페이지
	 * @param scheduled 금통위 일정에 있는 날이면 참. 일정에 없는 날 값이 바뀐 경우는 거짓
	 */
	static TemplateUpdate update(LocalDate date, BigDecimal before, BigDecimal after, String statementUrl,
		boolean scheduled) {
		Decision decision = switch (Integer.signum(after.compareTo(before))) {
			case 1 -> Decision.RAISE;
			case -1 -> Decision.CUT;
			default -> Decision.HOLD;
		};
		String from = rate(before);
		String to = rate(after);
		String title;
		String summary;
		switch (decision) {
			case RAISE -> {
				title = "한국은행 기준금리 인상 (연 " + from + "% → 연 " + to + "%)";
				summary = "한국은행이 기준금리를 연 " + from + "%에서 연 " + to + "%로 올렸어요.";
			}
			case CUT -> {
				title = "한국은행 기준금리 인하 (연 " + from + "% → 연 " + to + "%)";
				summary = "한국은행이 기준금리를 연 " + from + "%에서 연 " + to + "%로 내렸어요.";
			}
			default -> {
				title = "한국은행 기준금리 동결 (연 " + to + "%)";
				summary = "한국은행이 기준금리를 연 " + to + "%로 그대로 두었어요.";
			}
		}
		ObjectNode payload = JSON.createObjectNode();
		payload.put("decision", decision.name());
		payload.put("before", from);
		payload.put("after", to);
		payload.put("scheduled", scheduled);
		NewUpdateItem item = new NewUpdateItem(UpdateSource.BOK, date.toString(), UpdateType.BASE_RATE, title, date,
			null, statementUrl == null || statementUrl.isBlank() ? BASE_RATE_PAGE : statementUrl,
			UpdateTargetKind.MARKET, null, null, null, false, JSON.writeValueAsString(payload), UpdateStatus.EXPLAINED);
		TemplateExplanation explanation = new TemplateExplanation(summary,
			List.of(TemplateExplanation.Item.of("결정일: " + EtfChangeTemplate.date(date))), List.of(BASE_RATE_TERM));
		return new TemplateUpdate(item, explanation);
	}

	/** 소수 둘째 자리(2.5 → 2.50) */
	static String rate(BigDecimal value) {
		return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
	}
}
