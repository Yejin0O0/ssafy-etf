package com.ssafy.etf.updates;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 템플릿 해설을 메모리에 둔 가짜 Mapper. SQL은 {@code TemplateUpdateWriterTest}(DbTest)가 본다.
 */
class FakeTemplateUpdateMapper implements TemplateUpdateMapper {

	final Map<Long, String> explanations = new HashMap<>();

	@Override
	public void insertExplanation(long itemId, String content, LocalDateTime now) {
		explanations.put(itemId, content);
	}

	@Override
	public int hideDelistingUpdates(String ticker, LocalDateTime now) {
		return 0;
	}
}
