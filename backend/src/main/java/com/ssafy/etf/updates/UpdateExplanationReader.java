package com.ssafy.etf.updates;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 저장된 해설 JSON({@code update_explanation.content}, updates-content.md 5절)을 응답으로 읽는다. 읽지 못하면 해설이 없는 것으로 보고 기본
 * 문구를 보인다.
 */
final class UpdateExplanationReader {

	private static final Logger log = LoggerFactory.getLogger(UpdateExplanationReader.class);

	private final JsonMapper jsonMapper;

	UpdateExplanationReader(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	/** 해설. 없거나 읽지 못하면 {@code null} */
	UpdateExplanationResponse read(long updateId, String content) {
		if (content == null || content.isBlank()) {
			return null;
		}
		try {
			JsonNode root = jsonMapper.readTree(content);
			String summary = text(root, "summary");
			if (summary == null) {
				log.warn("해설에 한줄요약이 없어 기본 문구로 보인다: updateId={}", updateId);
				return null;
			}
			List<UpdateExplanationItemResponse> items = new ArrayList<>();
			for (JsonNode item : root.path("items")) {
				String sentence = text(item, "sentence");
				String evidence = text(item, "evidence");
				if (sentence != null && evidence != null) {
					items.add(new UpdateExplanationItemResponse(sentence, evidence));
				}
			}
			List<UpdateExplanationTermResponse> terms = new ArrayList<>();
			for (JsonNode term : root.path("terms")) {
				String name = text(term, "term");
				String description = text(term, "description");
				if (name != null && description != null) {
					terms.add(new UpdateExplanationTermResponse(name, description));
				}
			}
			return new UpdateExplanationResponse(summary, List.copyOf(items), List.copyOf(terms));
		} catch (JacksonException e) {
			// 내용은 로그에 남기지 않는다
			log.warn("해설 JSON을 읽지 못해 기본 문구로 보인다: updateId={}", updateId);
			return null;
		}
	}

	private static String text(JsonNode node, String field) {
		JsonNode value = node.get(field);
		if (value == null || !value.isString() || value.asString().isBlank()) {
			return null;
		}
		return value.asString();
	}
}
