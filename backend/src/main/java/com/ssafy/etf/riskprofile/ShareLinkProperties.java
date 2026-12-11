package com.ssafy.etf.riskprofile;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 공유 링크 미리보기 설정 (MVP-T09).
 *
 * @param baseUrl 브라우저가 여는 FE 주소. OG 이미지·주소는 절대 주소여야 해서 이 주소 뒤에 경로를 붙인다
 */
@ConfigurationProperties("etf.share")
public record ShareLinkProperties(@DefaultValue("http://localhost:5173") String baseUrl) {
}
