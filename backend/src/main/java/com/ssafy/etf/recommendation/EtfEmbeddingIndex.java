package com.ssafy.etf.recommendation;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 저장된 ETF 임베딩을 메모리({@code Map<ticker, float[]>})에 올려 둔다 (ADR 0024). 서버가 뜰 때와 임베딩 생성 배치 뒤에 다시 읽는다. 지금 쓰는 모델의
 * 벡터만 읽고, 상장폐지 ETF의 마지막 임베딩도 읽는다. 벡터는 길이를 1로 맞춰 둔다.
 */
@Component
public class EtfEmbeddingIndex {
	private static final Logger log = LoggerFactory.getLogger(EtfEmbeddingIndex.class);

	private final EtfEmbeddingMapper mapper;
	private final String model;
	private volatile Map<String, float[]> vectors = Map.of();

	public EtfEmbeddingIndex(EtfEmbeddingMapper mapper,
		@Value("${etf.embedding.model:text-embedding-3-small}")
		String model) {
		this.mapper = mapper;
		this.model = model;
	}

	/** 통째로 바꿔 끼운다. 읽는 중인 요청은 바꾸기 전 묶음을 그대로 쓴다 */
	@EventListener(ApplicationReadyEvent.class)
	public void reload() {
		Map<String, float[]> loaded = new HashMap<>();
		for (EtfEmbeddingVectorRow row : mapper.findVectors(model)) {
			loaded.put(row.ticker(), normalize(EtfEmbeddingVector.fromBytes(row.vector())));
		}
		vectors = Map.copyOf(loaded);
		log.info("임베딩을 메모리에 올렸다. model={}, count={}", model, loaded.size());
	}

	/** 길이를 1로 맞춘 벡터. 없으면 빈 값이다(0으로 대체하지 않는다) */
	public Optional<float[]> find(String ticker) {
		return Optional.ofNullable(vectors.get(ticker));
	}

	/** 길이를 1로 맞춘 새 배열. 코사인 유사도를 내적으로 구하려고 미리 맞춘다 */
	static float[] normalize(float[] vector) {
		double sum = 0;
		for (float value : vector) {
			sum += (double)value * value;
		}
		double norm = Math.sqrt(sum);
		float[] unit = new float[vector.length];
		for (int i = 0; i < vector.length; i++) {
			unit[i] = (float)(vector[i] / norm);
		}
		return unit;
	}
}
