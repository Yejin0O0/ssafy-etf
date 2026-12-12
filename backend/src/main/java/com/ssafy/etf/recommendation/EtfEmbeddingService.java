package com.ssafy.etf.recommendation;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 상장 ETF마다 기초지수명과 상위 10개 구성종목명으로 임베딩을 만들어 저장한다 (MVP-L09, ADR 0024). 수집 배치 뒤에 부른다.
 * <ul>
 *   <li>임베딩이 없으면 새로 만들고, 입력 텍스트의 해시나 모델이 바뀌었으면 다시 만든다. 같으면 그대로 둔다.</li>
 *   <li>구성종목명이 없으면 만들지 않고 입력 누락으로 돌려준다.</li>
 *   <li>API 호출이 실패하면 그 종목만 실패로 남기고 다음 종목으로 넘어간다. 기존 임베딩은 덮어쓰지 않는다. 다음 배치에서 해시가 여전히 다르거나
 *   임베딩이 없으므로 다시 시도된다.</li>
 * </ul>
 * 상장폐지 ETF는 다루지 않는다. 마지막 임베딩과 입력 텍스트를 그대로 둔다. 끝나면 메모리의 임베딩({@link EtfEmbeddingIndex})을 다시 읽어 다음 추천
 * 갱신부터 반영한다.
 */
@Service
public class EtfEmbeddingService {
	private static final Logger log = LoggerFactory.getLogger(EtfEmbeddingService.class);

	private final EtfEmbeddingMapper mapper;
	private final EmbeddingClient client;
	private final Clock clock;
	private final EtfEmbeddingIndex index;

	public EtfEmbeddingService(EtfEmbeddingMapper mapper, EmbeddingClient client, Clock clock,
		EtfEmbeddingIndex index) {
		this.mapper = mapper;
		this.client = client;
		this.clock = clock;
		this.index = index;
	}

	/**
	 * 행마다 따로 저장한다. 한 종목의 API 실패가 다른 종목의 저장을 되돌리지 않는다. DB 오류는 작업 자체의 실패로 보고 그대로 던진다. 이미 저장한 종목은
	 * 남고, 다음 실행에서 해시 비교로 이어서 처리한다.
	 */
	public EtfEmbeddingBatchResult generateAll() {
		Map<String, EtfEmbeddingState> states = mapper.findStates().stream()
			.collect(Collectors.toMap(EtfEmbeddingState::ticker, Function.identity()));
		int created = 0;
		int updated = 0;
		int reused = 0;
		List<String> missingInput = new ArrayList<>();
		List<String> failed = new ArrayList<>();
		for (Input input : groupByTicker(mapper.findSources())) {
			String text = EtfEmbeddingText.compose(input.indexName(), input.holdingNames()).orElse(null);
			if (text == null) {
				missingInput.add(input.ticker());
				continue;
			}
			String hash = EtfEmbeddingText.hash(text);
			EtfEmbeddingState state = states.get(input.ticker());
			if (state != null && state.textHash().equals(hash) && state.model().equals(client.model())) {
				reused++;
				continue;
			}
			float[] vector;
			try {
				vector = client.embed(text);
			} catch (EmbeddingFailedException ex) {
				log.warn("임베딩 생성 실패. 다음 배치에서 다시 시도한다. ticker={}, {}", input.ticker(), ex.getMessage());
				failed.add(input.ticker());
				continue;
			}
			mapper.upsert(new EtfEmbeddingRow(input.ticker(), EtfEmbeddingVector.toBytes(vector), text, hash,
				client.model(), LocalDateTime.now(clock)));
			if (state == null) {
				created++;
			} else {
				updated++;
			}
		}
		index.reload();
		EtfEmbeddingBatchResult result = new EtfEmbeddingBatchResult(created, updated, reused, missingInput, failed);
		log.info("임베딩 생성 배치 완료. created={}, updated={}, reused={}, missingInput={}, failed={}", created, updated,
			reused, missingInput.size(), failed.size());
		if (!missingInput.isEmpty()) {
			log.warn("구성종목명이 없어 임베딩을 만들지 않았다. tickers={}", missingInput);
		}
		return result;
	}

	private static List<Input> groupByTicker(List<EtfEmbeddingSource> sources) {
		Map<String, Input> inputs = new LinkedHashMap<>();
		for (EtfEmbeddingSource source : sources) {
			Input input = inputs.computeIfAbsent(source.ticker(), ticker -> new Input(ticker,
				isBlank(source.indexNameKrx()) ? source.indexNameEtfro() : source.indexNameKrx(), new ArrayList<>()));
			if (source.holdingName() != null) {
				input.holdingNames().add(source.holdingName());
			}
		}
		return List.copyOf(inputs.values());
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	/** 기초지수명은 KRX 지수명, 없으면 ETFro 지수명이다 (MVP-L09) */
	private record Input(String ticker, String indexName, List<String> holdingNames) {
	}
}
