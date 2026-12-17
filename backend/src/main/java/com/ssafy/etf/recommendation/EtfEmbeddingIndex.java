package com.ssafy.etf.recommendation;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * 저장된 ETF 임베딩을 메모리({@code Map<ticker, float[]>})에 올려 둔다 (ADR 0024). 서버가 뜰 때와 임베딩 생성 배치 뒤에 다시 읽는다. 지금 쓰는 모델의
 * 벡터만 읽고, 상장폐지 ETF의 마지막 임베딩도 읽는다. 벡터는 길이를 1로 맞춰 둔다. 쓸 수 없는 벡터(길이 오류, 설정과 다른 차원, 영벡터, 비유한 값)는
 * 경고를 남기고 빼서, 한 행 때문에 서버 시작이나 추천 요청이 실패하지 않게 한다. 빠진 ETF는 임베딩이 없는 ETF로 다룬다(MVP-L04). 조회 자체가 DB 오류로
 * 실패하면 오류를 남기고 이전 묶음을 그대로 둔다(서버 시작 때는 빈 묶음). 추천 기능만 반영 대기가 되고 서버 전체는 뜬다. 임베딩 작업 뒤에는
 * {@link #reloadOrThrow()}로 읽어 실패를 작업 실패로 넘긴다. 다음 실행이 저장된 벡터를 재사용하며 다시 읽는다(PR #271 리뷰). 한 계산은
 * {@link #snapshot()}으로 잡은 한 묶음만 쓴다.
 */
@Component
public class EtfEmbeddingIndex {
	private static final Logger log = LoggerFactory.getLogger(EtfEmbeddingIndex.class);

	/** 인덱스 버전의 시작값을 고른다 */
	private static final SecureRandom VERSION_SEED = new SecureRandom();

	private final EtfEmbeddingMapper mapper;
	private final String model;
	private final int dimensions;
	/**
	 * 다시 읽을 때마다 1씩 늘어난다. 자연어 검색의 interpretationKey에 들어간다(ADR 0036). 서버를 다시 띄우면 이전 프로세스의 버전과
	 * 겹치지 않도록 임의의 값에서 시작한다
	 */
	private final AtomicLong versions = new AtomicLong(VERSION_SEED.nextLong());
	private volatile Snapshot current = new Snapshot(Map.of(), 0);

	public EtfEmbeddingIndex(EtfEmbeddingMapper mapper,
		@Value("${etf.embedding.model:text-embedding-3-small}")
		String model,
		@Value("${etf.embedding.dimensions:1536}")
		int dimensions) {
		this.mapper = mapper;
		this.model = model;
		this.dimensions = dimensions;
	}

	/** 통째로 바꿔 끼운다. 이미 잡은 스냅샷은 바꾸기 전 묶음을 그대로 쓴다. 조회가 DB 오류로 실패하면 이전 묶음을 그대로 둔다 */
	@EventListener(ApplicationReadyEvent.class)
	public void reload() {
		try {
			reloadOrThrow();
		} catch (DataAccessException ex) {
			log.error("임베딩을 읽지 못해 이전 묶음을 그대로 쓴다. model={}, count={}", model, current.vectors().size(), ex);
		}
	}

	/**
	 * {@link #reload()}와 같지만 조회의 DB 오류를 그대로 던진다. 이전 묶음은 그대로 남는다. 조회와 교체를 한 번에 하나씩 해서, 서버 시작의 읽기와
	 * 임베딩 작업 뒤의 읽기가 겹쳐도 먼저 읽은 예전 벡터가 나중에 교체되지 않는다(PR #271 리뷰)
	 */
	public synchronized void reloadOrThrow() {
		List<EtfEmbeddingVectorRow> rows = mapper.findVectors(model);
		Map<String, float[]> loaded = new HashMap<>();
		int skipped = 0;
		for (EtfEmbeddingVectorRow row : rows) {
			Optional<float[]> unit = usable(row);
			if (unit.isPresent()) {
				loaded.put(row.ticker(), unit.get());
			} else {
				skipped++;
			}
		}
		current = new Snapshot(Map.copyOf(loaded), versions.incrementAndGet());
		log.info("임베딩을 메모리에 올렸다. model={}, count={}, skipped={}", model, loaded.size(), skipped);
	}

	/** 지금 묶음. 한 계산 안의 모든 조회는 같은 스냅샷으로 한다 */
	public Snapshot snapshot() {
		return current;
	}

	/**
	 * 어느 한 시점에 메모리에 올린 임베딩 묶음
	 *
	 * @param version 이 묶음을 올린 차례. 다시 읽으면 바뀐다
	 */
	public record Snapshot(Map<String, float[]> vectors, long version) {

		/**
		 * 길이를 1로 맞춘 벡터. 없으면 빈 값이다(0으로 대체하지 않는다). 메모리의 배열을 그대로 돌려주므로 읽기만 한다.
		 */
		Optional<float[]> find(String ticker) {
			return Optional.ofNullable(vectors.get(ticker));
		}

		/**
		 * 길이를 1로 맞춘 검색어 벡터와 이 ETF 임베딩의 코사인 유사도 (MVP-L10). 임베딩이 없으면 빈 값이다.
		 *
		 * @param unitQuery {@link #normalize(float[])}로 길이를 1로 맞춘 벡터
		 */
		public OptionalDouble similarity(String ticker, float[] unitQuery) {
			float[] unit = vectors.get(ticker);
			if (unit == null || unit.length != unitQuery.length) {
				return OptionalDouble.empty();
			}
			double dot = 0;
			for (int i = 0; i < unit.length; i++) {
				dot += (double)unit[i] * unitQuery[i];
			}
			return OptionalDouble.of(dot);
		}
	}

	private Optional<float[]> usable(EtfEmbeddingVectorRow row) {
		if (row.vector().length != dimensions * Float.BYTES) {
			log.warn("임베딩 차원이 설정과 달라 뺀다. ticker={}, bytes={}, dimensions={}", row.ticker(), row.vector().length,
				dimensions);
			return Optional.empty();
		}
		float[] unit = normalize(EtfEmbeddingVector.fromBytes(row.vector()));
		for (float value : unit) {
			if (!Float.isFinite(value)) {
				log.warn("영벡터이거나 유한하지 않은 값이 있어 임베딩을 뺀다. ticker={}", row.ticker());
				return Optional.empty();
			}
		}
		return Optional.of(unit);
	}

	/** 길이를 1로 맞춘 새 배열. 코사인 유사도를 내적으로 구하려고 미리 맞춘다 */
	public static float[] normalize(float[] vector) {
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
