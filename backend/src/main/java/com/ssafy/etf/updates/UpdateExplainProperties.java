package com.ssafy.etf.updates;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 소식 해설 설정 (data-pipeline.md '해설 ({@code UPDATE_EXPLAIN})'). GMS 주소와 키는 ETF 임베딩 설정({@code etf.embedding})을 같이 쓴다.
 *
 * @param enabled 꺼 두면 LLM을 부르지 않고 GMS를 부를 수 없을 때처럼 소식을 미룬다(dummy 프로필)
 * @param model 해설 생성과 검사용 LLM 모델({@code UPDATE_LLM_MODEL})
 * @param promptVersion 프롬프트·금지 표현 리소스 파일 버전. 올리면 다시 만들기로 옛 버전 해설을 다시 만든다
 * @param dailyCallLimit 하루(한국 날짜) 해설 LLM 호출 한도. 생성과 검사용 LLM 호출을 함께 센다
 */
@ConfigurationProperties("etf.updates.explain")
public record UpdateExplainProperties(
	@DefaultValue("true") boolean enabled,
	@DefaultValue("gpt-4.1-mini") String model,
	@DefaultValue("v1") String promptVersion,
	@DefaultValue("120") int dailyCallLimit) {
}
