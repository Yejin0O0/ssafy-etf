package com.ssafy.etf.riskprofile;

import java.util.Set;
import java.util.StringJoiner;

import org.springframework.web.util.HtmlUtils;

/**
 * 공유 링크 HTML (MVP-T08·T09). 링크 미리보기(카카오톡 등)가 읽을 OG 메타를 담고, 브라우저는 FE 공유 화면으로 넘긴다.
 * 코드 표(테스트 콘텐츠 6절)에 있는 값만 쓰고, 주소에서 온 값은 그대로 되돌려 주지 않는다. HTML에 넣는 값은 모두 이스케이프한다.
 */
class ShareLinkPage {

	private static final Set<String> PERIODS = Set.of("lt1y", "1to3y", "gt3y");
	private static final Set<String> TOPICS = Set.of("semiconductor", "ai", "battery", "any");
	private static final Set<String> REFS = Set.of("share", "copy");

	private static final String SITE = "ETF 시작 가이드";
	private static final String DEFAULT_TITLE = "나는 어떤 투자 스타일일까? · " + SITE;
	private static final String DEFAULT_DESCRIPTION = "11문항 · 약 2분. 로그인 없이 내 투자 스타일을 알아봐요.";
	private static final String DEFAULT_IMAGE = "/og/default.png";
	private static final String START = "/test";

	private final RiskProfileTypes types;
	private final String baseUrl;

	ShareLinkPage(RiskProfileTypes types, String baseUrl) {
		this.types = types;
		this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
	}

	/** 유형 코드가 모르는 값이면 서비스 기본 OG에 시작 화면으로 넘긴다 */
	String render(String code, String period, String topic, String ref) {
		return types.find(code)
			.map(type -> {
				String suffix = code + allowedQuery(period, topic, ref);
				return page(titleOf(type.name()), descriptionOf(type),
					imageOf(type), "/share/" + suffix, "/test/shared/" + suffix);
			})
			.orElseGet(() -> page(DEFAULT_TITLE, DEFAULT_DESCRIPTION, DEFAULT_IMAGE, START, START));
	}

	private static String allowedQuery(String period, String topic, String ref) {
		StringJoiner query = new StringJoiner("&", "?", "").setEmptyValue("");
		addIfKnown(query, "period", period, PERIODS);
		addIfKnown(query, "topic", topic, TOPICS);
		addIfKnown(query, "ref", ref, REFS);
		return query.toString();
	}

	private static void addIfKnown(StringJoiner query, String name, String value, Set<String> known) {
		if (value != null && known.contains(value)) {
			query.add(name + "=" + value);
		}
	}

	// 미리보기 설명은 유형 한마디다(MVP-T09). 한마디가 정해지지 않은(null·빈 문자열) 유형은 이름으로 만든 문장을 쓴다
	private static String descriptionOf(RiskProfileTypes.Type type) {
		return type.tagline() == null || type.tagline().isBlank() ? type.name() + "의 투자 스타일을 확인해 보세요." : type.tagline();
	}

	private static String imageOf(RiskProfileTypes.Type type) {
		return type.ogImage() == null ? DEFAULT_IMAGE : type.ogImage();
	}

	// '나는 차곡차곡 수집가래!', '나는 꼼꼼한 단골이래!'처럼 받침에 따라 붙인다 (FE 공유창 제목과 같다)
	static String titleOf(String name) {
		char last = name.charAt(name.length() - 1);
		boolean hasFinal = last >= '가' && last <= '힣' && (last - '가') % 28 != 0;
		return "나는 " + name + (hasFinal ? "이래!" : "래!");
	}

	private String page(String title, String description, String imagePath, String canonicalPath, String target) {
		String safeTitle = HtmlUtils.htmlEscape(title);
		String safeDescription = HtmlUtils.htmlEscape(description);
		String image = HtmlUtils.htmlEscape(baseUrl + imagePath);
		String url = HtmlUtils.htmlEscape(baseUrl + canonicalPath);
		String go = HtmlUtils.htmlEscape(target);
		return """
			<!DOCTYPE html>
			<html lang="ko">
			<head>
			<meta charset="UTF-8">
			<title>%1$s</title>
			<meta name="description" content="%2$s">
			<meta property="og:type" content="website">
			<meta property="og:site_name" content="%6$s">
			<meta property="og:title" content="%1$s">
			<meta property="og:description" content="%2$s">
			<meta property="og:image" content="%3$s">
			<meta property="og:image:width" content="1200">
			<meta property="og:image:height" content="630">
			<meta property="og:url" content="%4$s">
			<meta name="twitter:card" content="summary_large_image">
			<meta http-equiv="refresh" content="0;url=%5$s">
			</head>
			<body>
			<p><a href="%5$s">%1$s</a></p>
			</body>
			</html>
			""".formatted(safeTitle, safeDescription, image, url, go, HtmlUtils.htmlEscape(SITE));
	}
}
