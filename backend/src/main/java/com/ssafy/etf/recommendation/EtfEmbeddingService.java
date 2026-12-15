package com.ssafy.etf.recommendation;

import java.time.Clock;
import java.time.LocalDate;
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

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.datacollect.EmbeddingGenerator;
import com.ssafy.etf.datacollect.EmbeddingOutcome;

/**
 * ETF마다 기초지수명과 상위 10종목 스냅샷의 구성종목명으로 임베딩을 만들어 저장한다 (MVP-L09, ADR 0024). 임베딩 작업({@code EMBEDDING})이
 * {@link EmbeddingGenerator}로 부른다.
 * <ul>
 *   <li>상장 ETF: 임베딩이 없으면 새로 만들고, 입력 텍스트의 해시나 모델이 바뀌었으면 다시 만든다. 같으면 그대로 둔다. 구성종목명이 없으면 만들지
 *   않고 입력 누락(②)으로 남긴다. 다음 실행에서 다시 본다.</li>
 *   <li>상장폐지 ETF: 임베딩이 없는 종목만 상장 중 마지막 스냅샷으로 만든다. 쓸 이름이 없으면 '임베딩 생성 불가'(④)로 남기고 지금 폐지 기간에는
 *   다시 처리하지 않는다. 이전 임베딩이 있으면 마지막 임베딩을 보존한다.</li>
 *   <li>API 호출이 실패하면 그 종목만 ①로 남기고 다음 종목으로 넘어간다. 기존 임베딩은 덮어쓰지 않고 다음 실행에서 다시 시도한다.</li>
 * </ul>
 * 실패 행은 {@code batch_failed_item}에 기준일로 남긴다. ①·②는 종목마다 최신 기준일 하나만 두고, 다시 시도할 이유가 없어지면 지운다(data-pipeline.md
 * 수집 이력). 끝나면 메모리의 임베딩({@link EtfEmbeddingIndex})을 다시 읽어 다음 추천 갱신부터 반영한다.
 */
@Service
public class EtfEmbeddingService implements EmbeddingGenerator {
	private static final Logger log = LoggerFactory.getLogger(EtfEmbeddingService.class);
	private static final int MAX_ERROR_MESSAGE = 1000;
	private static final String MISSING_INPUT = "입력 누락: 상위 10종목 스냅샷에 쓸 구성종목명이 없다";
	private static final String GENERATION_IMPOSSIBLE = "생성 불가: 상장폐지 전 마지막 상위 10종목 스냅샷에 쓸 구성종목명이 없다";

	private final EtfEmbeddingMapper mapper;
	private final EmbeddingClient client;
	private final Clock clock;
	private final EtfEmbeddingIndex index;
	private final EtfEmbeddingFailureRecorder failureRecorder;

	public EtfEmbeddingService(EtfEmbeddingMapper mapper, EmbeddingClient client, Clock clock,
		EtfEmbeddingIndex index, EtfEmbeddingFailureRecorder failureRecorder) {
		this.mapper = mapper;
		this.client = client;
		this.clock = clock;
		this.index = index;
		this.failureRecorder = failureRecorder;
	}

	/**
	 * 임베딩 작업 하나를 돈다. 행마다 따로 저장한다. 한 종목의 API 실패가 다른 종목의 저장을 되돌리지 않는다. DB 오류는 작업 자체의 실패로 보고 그대로 던진다. 이미 저장한 종목은
	 * 남고, 다음 실행에서 해시 비교로 이어서 처리한다.
	 *
	 * @param baseDate 이 {@code EMBEDDING} 실행의 기준일(목표 거래일). 실패 행의 기준일이다
	 */
	public EtfEmbeddingBatchResult generateAll(LocalDate baseDate) {
		mapper.deleteRetryableFailedItemsOfDelistedWithEmbedding();
		Map<String, EtfEmbeddingState> states = mapper.findStates().stream()
			.collect(Collectors.toMap(EtfEmbeddingState::ticker, Function.identity()));
		int created = 0;
		int updated = 0;
		int reused = 0;
		List<String> missingInput = new ArrayList<>();
		List<String> generationImpossible = new ArrayList<>();
		List<String> failed = new ArrayList<>();
		String authFailure = null;
		for (Input input : groupByTicker(mapper.findSources())) {
			String text = EtfEmbeddingText.compose(input.indexName(), input.holdingNames()).orElse(null);
			if (text == null) {
				if (input.delisted()) {
					failureRecorder.recordGenerationImpossible(baseDate, input.ticker(), GENERATION_IMPOSSIBLE, now());
					generationImpossible.add(input.ticker());
				} else {
					failureRecorder.recordRetryable(baseDate, input.ticker(), BatchErrorType.NOT_REFLECTED,
						MISSING_INPUT,
						now());
					missingInput.add(input.ticker());
				}
				continue;
			}
			String hash = EtfEmbeddingText.hash(text);
			EtfEmbeddingState state = states.get(input.ticker());
			if (state != null && state.textHash().equals(hash) && state.model().equals(client.model())) {
				mapper.deleteRetryableFailedItems(input.ticker());
				reused++;
				continue;
			}
			float[] vector;
			try {
				vector = client.embed(text);
			} catch (EmbeddingAuthException ex) {
				// ③은 종목 실패로 남기지 않고(재시도 표) 남은 종목도 부르지 않는다. 키를 고친 뒤 수동 갱신으로 이어서 처리한다
				log.warn("임베딩 API 인증·요청 오류로 남은 종목을 부르지 않는다. ticker={}, {}", input.ticker(), ex.getMessage());
				authFailure = ex.getMessage();
				break;
			} catch (EmbeddingFailedException ex) {
				log.warn("임베딩 생성 실패. 다음 배치에서 다시 시도한다. ticker={}, {}", input.ticker(), ex.getMessage());
				failureRecorder.recordRetryable(baseDate, input.ticker(), BatchErrorType.TRANSIENT_CALL,
					truncate(ex.getMessage()),
					now());
				failed.add(input.ticker());
				continue;
			}
			mapper.upsert(new EtfEmbeddingRow(input.ticker(), EtfEmbeddingVector.toBytes(vector), text, hash,
				client.model(), now()));
			mapper.deleteFailedItems(input.ticker());
			if (state == null) {
				created++;
			} else {
				updated++;
			}
		}
		if (authFailure == null) {
			// 읽지 못하면 작업을 실패로 남겨 다음 실행이 다시 읽게 한다. 저장한 벡터는 다음 실행이 재사용한다
			index.reloadOrThrow();
		} else {
			// ③으로 멈췄으면 읽기 실패보다 ③ 분류를 남긴다. 다음 수동 갱신이 저장된 벡터를 재사용하며 다시 읽는다(PR #271 리뷰)
			index.reload();
		}
		EtfEmbeddingBatchResult result = new EtfEmbeddingBatchResult(created, updated, reused, missingInput,
			generationImpossible, failed, authFailure);
		log.info("임베딩 생성 배치 완료. baseDate={}, created={}, updated={}, reused={}, missingInput={}, "
			+ "generationImpossible={}, failed={}", baseDate, created, updated, reused, missingInput.size(),
			generationImpossible.size(), failed.size());
		if (!missingInput.isEmpty()) {
			log.warn("구성종목명이 없어 임베딩을 만들지 않았다. tickers={}", missingInput);
		}
		if (!generationImpossible.isEmpty()) {
			log.warn("상장폐지 ETF의 마지막 스냅샷에 쓸 구성종목명이 없어 임베딩 생성 불가로 남겼다. tickers={}", generationImpossible);
		}
		return result;
	}

	/** 임베딩 작업({@code EMBEDDING})이 부른다. 입력 누락(②)과 API 실패(①)는 다시 처리할 종목으로 센다 */
	@Override
	public EmbeddingOutcome generate(LocalDate baseDate) {
		EtfEmbeddingBatchResult result = generateAll(baseDate);
		return new EmbeddingOutcome(result.created() + result.updated() + result.reused(),
			result.missingInput().size() + result.failed().size(), result.generationImpossible().size(),
			result.authFailure());
	}

	/** {@code batch_failed_item.error_message}는 1000자까지다 */
	private static String truncate(String message) {
		return message == null || message.length() <= MAX_ERROR_MESSAGE ? message
			: message.substring(0, MAX_ERROR_MESSAGE);
	}

	private LocalDateTime now() {
		return LocalDateTime.now(clock);
	}

	private static List<Input> groupByTicker(List<EtfEmbeddingSource> sources) {
		Map<String, Input> inputs = new LinkedHashMap<>();
		for (EtfEmbeddingSource source : sources) {
			Input input = inputs.computeIfAbsent(source.ticker(), ticker -> new Input(ticker,
				isBlank(source.indexNameKrx()) ? source.indexNameEtfro() : source.indexNameKrx(), new ArrayList<>(),
				source.delisted()));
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
	private record Input(String ticker, String indexName, List<String> holdingNames, boolean delisted) {
	}
}
