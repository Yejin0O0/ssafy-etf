package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 공유 링크 HTML (MVP-T09). 유형 이미지가 정해지지 않은 유형은 기본 OG 이미지를 쓴다.
 */
class ShareLinkPageTest {

	private static final String BASE = "https://example.test";

	@Test
	@DisplayName("유형 이미지가 없으면 기본 OG 이미지를 쓴다")
	void defaultOgImageWhenTypeImageMissing() {
		RiskProfileTypes types = new RiskProfileTypes(
			Map.of("S-M-I", new RiskProfileTypes.Type("차곡차곡 수집가", null, null)));

		String html = new ShareLinkPage(types, BASE).render("S-M-I", null, null, null);

		assertThat(html).contains("<meta property=\"og:image\" content=\"" + BASE + "/og/default.png\">");
	}

	@Test
	@DisplayName("OG 주소는 허용 쿼리만 담은 공유 링크이고 브라우저는 공유 화면으로 이동한다")
	void separatesCanonicalUrlFromBrowserTarget() {
		RiskProfileTypes types = new RiskProfileTypes(
			Map.of("S-M-I", new RiskProfileTypes.Type("차곡차곡 수집가", null, null)));

		String html = new ShareLinkPage(types, BASE).render("S-M-I", "lt1y", "unknown", "share");
		String suffix = "S-M-I?period=lt1y&amp;ref=share";

		assertThat(html).contains("<meta property=\"og:url\" content=\"" + BASE + "/share/" + suffix + "\">")
			.contains("<meta http-equiv=\"refresh\" content=\"0;url=/test/shared/" + suffix + "\">")
			.doesNotContain("unknown");
	}

	@Test
	@DisplayName("HTML에 넣는 이름과 주소의 꺾쇠·따옴표·앰퍼샌드는 이스케이프한다")
	void escapesEveryValue() {
		RiskProfileTypes types = new RiskProfileTypes(
			Map.of("S-M-I", new RiskProfileTypes.Type("<b>\"&수집가", "<i>한마디", "/og/a\"><script>.png")));

		String html = new ShareLinkPage(types, "http://x/\"><script>").render("S-M-I", null, null, null);

		assertThat(html).doesNotContain("<b>").doesNotContain("<i>").doesNotContain("<script>")
			.doesNotContain("\"&수집가");
		assertThat(html).contains("&lt;b&gt;&quot;&amp;수집가");
	}

	@Test
	@DisplayName("받침이 있는 이름은 '이래!', 없는 이름은 '래!'를 붙인다")
	void titleFollowsFinalConsonant() {
		RiskProfileTypes types = new RiskProfileTypes(Map.of(
			"S-T-I", new RiskProfileTypes.Type("꼼꼼한 단골", null, null),
			"S-M-I", new RiskProfileTypes.Type("차곡차곡 수집가", null, null)));
		ShareLinkPage page = new ShareLinkPage(types, BASE);

		assertThat(page.render("S-T-I", null, null, null)).contains("content=\"나는 꼼꼼한 단골이래!\"");
		assertThat(page.render("S-M-I", null, null, null)).contains("content=\"나는 차곡차곡 수집가래!\"");
	}

	@Test
	@DisplayName("유형 한마디가 있으면 OG 설명은 그 한마디다")
	void ogDescriptionIsTagline() {
		RiskProfileTypes types = new RiskProfileTypes(
			Map.of("S-M-I", new RiskProfileTypes.Type("차곡차곡 수집가", "조금씩, 고르게, 꼬박꼬박 모아요", null)));

		String html = new ShareLinkPage(types, BASE).render("S-M-I", null, null, null);

		assertThat(html).contains("<meta property=\"og:description\" content=\"조금씩, 고르게, 꼬박꼬박 모아요\">")
			.contains("<meta name=\"description\" content=\"조금씩, 고르게, 꼬박꼬박 모아요\">");
	}

	@Test
	@DisplayName("유형 한마디가 정해지지 않았으면(null·빈 문자열) OG 설명은 '{이름}의 투자 스타일을 확인해 보세요.'다")
	void ogDescriptionFallsBackWithoutTagline() {
		RiskProfileTypes types = new RiskProfileTypes(Map.of(
			"S-M-I", new RiskProfileTypes.Type("차곡차곡 수집가", null, null),
			"S-M-G", new RiskProfileTypes.Type("느린 완성가", " ", null)));
		ShareLinkPage page = new ShareLinkPage(types, BASE);

		assertThat(page.render("S-M-G", null, null, null))
			.contains("<meta property=\"og:description\" content=\"느린 완성가의 투자 스타일을 확인해 보세요.\">");
		assertThat(page.render("S-M-I", null, null, null))
			.contains("<meta property=\"og:description\" content=\"차곡차곡 수집가의 투자 스타일을 확인해 보세요.\">");
	}
}
