package com.ssafy.etf.etf;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.recommendation.EmbeddingClient;
import com.ssafy.etf.recommendation.EmbeddingFailedException;
import com.ssafy.etf.recommendation.EtfEmbeddingIndex;

import tools.jackson.databind.json.JsonMapper;

/**
 * 검색어 하나를 종목 검색이나 자연어 검색으로 처리한다 (MVP-S02·L10, ADR 0036). 일반 목록과 AI 추천 카드가 같은 결과로 좁힌다.
 * <p>
 * 정규화한 검색어로 종목 검색을 먼저 하고, 결과가 0개일 때만 자연어 검색을 한다. 두 결과를 섞지 않는다. 자연어 검색은 GMS LLM으로 검색어 원문을 해석하고,
 * 남은 검색어가 있으면 그 말만 임베딩해 메모리 인덱스와 유사도를 계산한다. 해석과 검색어 벡터는 정규화한 검색어별로 캐시한다.
 * <p>
 * GMS를 부르므로 DB 트랜잭션 밖에서 부른다. 검색어 원문과 남은 검색어는 로그에 남기지 않는다.
 */
@Service
public class EtfSearchService {

	static final Duration CACHE_TTL = Duration.ofMinutes(10);
	static final int CACHE_MAX_SIZE = 1_000;

	private static final Logger log = LoggerFactory.getLogger(EtfSearchService.class);
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final EtfListMapper mapper;
	private final SearchInterpreter interpreter;
	private final EmbeddingClient embeddingClient;
	private final EtfEmbeddingIndex index;
	private final double similarityThreshold;
	private final SearchInterpretationCache<Interpreted> cache;

	public EtfSearchService(EtfListMapper mapper, SearchInterpreter interpreter, EmbeddingClient embeddingClient,
		EtfEmbeddingIndex index, EtfSearchProperties properties, Clock clock) {
		this.mapper = mapper;
		this.interpreter = interpreter;
		this.embeddingClient = embeddingClient;
		this.index = index;
		this.similarityThreshold = properties.similarityThreshold();
		this.cache = new SearchInterpretationCache<>(clock, CACHE_TTL, CACHE_MAX_SIZE);
	}

	/**
	 * @param drop 해석 조건 중 뺄 것. 종목 검색이면 쓰지 않는다
	 * @param interpretationKey 같은 검색어의 이전 응답에서 받은 키. 새 검색이면 {@code null}
	 * @throws BusinessException 키가 서버의 키와 다르면 {@code ETF_SEARCH_INTERPRETATION_CHANGED}(409), GMS 호출이 실패하면
	 *     {@code EXTERNAL_SERVICE_ERROR}(502)
	 */
	public EtfSearchResult search(SearchKeyword keyword, Set<SearchConditionKey> drop, String interpretationKey) {
		List<EtfSearchMatch> nameMatches = matchNames(mapper.findListedSearchTargets(), keyword);
		if (!nameMatches.isEmpty()) {
			// 키를 보냈으면 이전 응답은 자연어 검색이었다. 그사이 종목 검색에 맞게 됐으면(새 상장, 종목명 변경) 결과가 바뀐 것이다
			if (interpretationKey != null) {
				throw interpretationChanged();
			}
			return new EtfSearchResult(nameMatches, null);
		}
		// 캐시 키는 정규화한 검색어다. 정규화하면 같아지는 입력("반도체 위주", "반도체위주")은 먼저 들어온 원문의 해석을 같이 쓴다(MVP-L10)
		Interpreted interpreted = cache.get(keyword.value(), () -> interpret(keyword));
		EtfEmbeddingIndex.Snapshot snapshot = index.snapshot();
		String key = key(interpreted.interpretation(), snapshot.version());
		if (interpretationKey != null && !interpretationKey.equals(key)) {
			throw interpretationChanged();
		}
		SearchInterpretation interpretation = interpreted.interpretation();
		List<SearchCondition> conditions = interpretation.conditions()
			.stream()
			.filter(condition -> !drop.contains(condition.key()))
			.toList();
		SearchInterpretationResponse response = new SearchInterpretationResponse(interpretation.searchIntent(),
			conditions, interpretation.hasRemainingMeaning(), key);
		if (interpretation.searchIntent() == SearchIntent.OTHER
			|| (conditions.isEmpty() && !interpretation.hasRemainingMeaning())) {
			return new EtfSearchResult(null, response);
		}
		float[] query = interpreted.unitQuery();
		Function<String, OptionalDouble> similarity = query == null ? null
			: ticker -> snapshot.similarity(ticker, query);
		List<String> tickers = SemanticSearchRanking.rank(targets(), conditions, similarity, similarityThreshold);
		List<EtfSearchMatch> matches = new ArrayList<>(tickers.size());
		for (int rank = 0; rank < tickers.size(); rank++) {
			matches.add(new EtfSearchMatch(tickers.get(rank), SearchMatchType.SEMANTIC, rank));
		}
		return new EtfSearchResult(List.copyOf(matches), response);
	}

	/**
	 * 종목 검색만 한다. 결과가 0개여도 자연어 검색을 하지 않고 GMS를 부르지 않는다. 검색 드롭다운이 쓴다(MVP-S01, MVP-L10 보충 검색창 예시).
	 */
	public EtfSearchResult searchByName(SearchKeyword keyword) {
		return new EtfSearchResult(matchNames(mapper.findListedSearchTargets(), keyword), null);
	}

	private static BusinessException interpretationChanged() {
		return new BusinessException(EtfErrorCode.ETF_SEARCH_INTERPRETATION_CHANGED, "검색 결과가 바뀌었습니다.");
	}

	/** 상장 ETF 전체의 종목명·종목코드를 정규화해 검색어와 비교한다. SQL에서는 NFKC를 할 수 없어 서버 코드에서 맞춘다. */
	public static List<EtfSearchMatch> matchNames(List<EtfSearchTarget> targets, SearchKeyword keyword) {
		return targets.stream()
			.flatMap(target -> keyword.match(target.getName(), target.getTicker())
				.map(type -> new EtfSearchMatch(target.getTicker(), type))
				.stream())
			.toList();
	}

	/** GMS로 해석하고 남은 검색어가 있으면 임베딩한다. 실패는 502로 바꾸고 캐시에 두지 않는다 */
	private Interpreted interpret(SearchKeyword keyword) {
		try {
			SearchInterpretation interpretation = interpreter.interpret(keyword.original(), mapper.findListedIssuers());
			float[] unitQuery = interpretation.hasRemainingMeaning()
				? EtfEmbeddingIndex.normalize(embeddingClient.embed(interpretation.remainingText())) : null;
			return new Interpreted(interpretation, unitQuery);
		} catch (SearchInterpretationFailedException | EmbeddingFailedException ex) {
			// 예외 메시지에는 검색어가 없다. 검색어 원문은 남기지 않는다
			log.warn("자연어 검색 GMS 호출 실패: {}", ex.getMessage());
			throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, "자연어 검색을 처리하지 못했습니다.");
		}
	}

	private List<SemanticSearchTarget> targets() {
		return mapper.findSemanticSearchTargets()
			.stream()
			.map(row -> new SemanticSearchTarget(row.ticker(), row.assetClass(), row.region(), themes(row.themes()),
				row.riskLevel(), row.yieldMultiple(), row.currencyHedged(), row.issuer(), row.totalFee(),
				row.distributionRate(), row.netAssets()))
			.toList();
	}

	/** 테마 JSON 배열. 비었거나 읽을 수 없으면 {@code null}이고 테마 조건을 통과하지 않는다 */
	private static List<String> themes(String json) {
		if (json == null) {
			return null;
		}
		try {
			return Arrays.stream(JSON.readValue(json, String[].class)).filter(Objects::nonNull).toList();
		} catch (RuntimeException ex) {
			return null;
		}
	}

	/** 조건 빼기 전 해석과 임베딩 인덱스 버전을 가리키는 키. drop과 정렬로는 바뀌지 않는다 */
	static String key(SearchInterpretation interpretation, long indexVersion) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
				.digest((interpretation.canonical() + "|" + indexVersion).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest, 0, 8);
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256을 쓸 수 없다", ex);
		}
	}

	/**
	 * 캐시에 두는 해석 결과
	 *
	 * @param unitQuery 길이를 1로 맞춘 남은 검색어 벡터. 남은 의미가 없으면 {@code null}
	 */
	private record Interpreted(SearchInterpretation interpretation, float[] unitQuery) {
	}
}
