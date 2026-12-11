package com.ssafy.etf.riskprofile;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Hidden;

/**
 * 공유 링크 {@code /share/{code}} (MVP-T08·T09, routes.md). /api 밖의 공개 주소다. 링크 미리보기용 OG 메타 HTML을 주고 FE 공유 화면
 * {@code /test/shared/{code}}로 넘긴다. JSON API가 아니라 API 명세에서 뺀다.
 */
@Hidden
@RestController
@EnableConfigurationProperties(ShareLinkProperties.class)
public class ShareLinkController {

	private final ShareLinkPage page;

	public ShareLinkController(RiskProfileTypes riskProfileTypes, ShareLinkProperties properties) {
		this.page = new ShareLinkPage(riskProfileTypes, properties.baseUrl());
	}

	@GetMapping(value = "/share/{code}", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
	public String share(
		@PathVariable
		String code,
		@RequestParam(required = false)
		String period,
		@RequestParam(required = false)
		String topic,
		@RequestParam(required = false)
		String ref) {
		return page.render(code, period, topic, ref);
	}
}
