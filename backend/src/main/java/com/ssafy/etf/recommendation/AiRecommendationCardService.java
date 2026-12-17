package com.ssafy.etf.recommendation;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.datacollect.TradingCalendarService;
import com.ssafy.etf.etf.EtfRowValues;
import com.ssafy.etf.etf.EtfSearchMatch;
import com.ssafy.etf.etf.EtfSearchResult;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.interestetf.InterestEtfMapper;

import tools.jackson.databind.json.JsonMapper;

/**
 * AI 추천 카드 (MVP-L03~L06). 상장 ETF에서 카드 제외 규칙(이미 관심 등록한 ETF 자체, 카드 필수값, 카드 안전 필터)을 통과한 후보를 추천 점수순으로
 * 정렬해 상위 3개를 고른다. 같은 기초지수라는 이유로 빼거나 묶지 않는다. 추천 입력은 저장하지 않는다.
 * <p>
 * 검색 중에는 일반 목록과 같은 검색어 처리 결과({@link EtfSearchResult}: 종목 검색 또는 자연어 검색)로 후보만 좁히고 점수는 새로 섞지 않는다
 * (MVP-L06·S02·L10). 자연어 검색의 정렬 조건은 카드 순위에 쓰지 않는다.
 */
@Service
public class AiRecommendationCardService {

	static final int CARD_SIZE = 3;

	private static final Logger log = LoggerFactory.getLogger(AiRecommendationCardService.class);
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final AiRecommendationCardMapper cardMapper;
	private final InterestEtfMapper interestEtfMapper;
	private final RecommendationRiskProfileService riskProfileService;
	private final SimilarityScoreService similarityScoreService;
	private final TradingCalendarService tradingCalendarService;
	private final Clock clock;

	public AiRecommendationCardService(AiRecommendationCardMapper cardMapper, InterestEtfMapper interestEtfMapper,
		RecommendationRiskProfileService riskProfileService, SimilarityScoreService similarityScoreService,
		TradingCalendarService tradingCalendarService, Clock clock) {
		this.cardMapper = cardMapper;
		this.interestEtfMapper = interestEtfMapper;
		this.riskProfileService = riskProfileService;
		this.similarityScoreService = similarityScoreService;
		this.tradingCalendarService = tradingCalendarService;
		this.clock = clock;
	}

	/**
	 * 회원은 계정의 테스트 결과와 관심 ETF를 읽는다. 읽기 전용 트랜잭션 하나로 같은 스냅샷에서 읽는다
	 *
	 * @param search 검색어 처리 결과. 검색 중이 아니면 {@code null}
	 */
	@Transactional(readOnly = true)
	public AiRecommendationCardResponse forMember(long memberId, EtfSearchResult search) {
		Optional<RecommendationRiskProfile> profile = riskProfileService.forMember(memberId);
		Set<String> interestTickers = Set.copyOf(interestEtfMapper.findTickers(memberId));
		List<AiRecommendationCardCandidate> candidates = candidates(profile, interestTickers, search);
		SimilarityScores similarity = similarityScoreService.calculate(memberId,
			candidates.stream().map(AiRecommendationCardCandidate::ticker).toList());
		return card(profile, similarity, candidates);
	}

	/**
	 * 비회원 입력을 검증한다. 테스트 결과가 없으면 카드 후보를 고르지 않으므로, 컨트롤러는 이 값이 거짓이면 검색(GMS)을 부르지 않는다
	 *
	 * @return 세 값을 보냈으면 true, 하나도 보내지 않았으면 false
	 * @throws com.ssafy.etf.global.exception.BusinessException 일부만 보냈거나 허용되지 않은 값이면 {@code INVALID_INPUT}
	 */
	public boolean hasGuestProfile(String profileType, String investmentPeriod, String interestTopic) {
		return riskProfileService.forGuest(profileType, investmentPeriod, interestTopic).isPresent();
	}

	/**
	 * 비회원은 요청에 실어 보낸 탭의 결과 다섯 값(유형 코드에 세 축)을 쓴다. 관심 ETF는 없다.
	 *
	 * @param search 검색어 처리 결과. 검색 중이 아니면 {@code null}
	 * @throws com.ssafy.etf.global.exception.BusinessException 일부만 보냈거나 허용되지 않은 값이면 {@code INVALID_INPUT}
	 */
	@Transactional(readOnly = true)
	public AiRecommendationCardResponse forGuest(String profileType, String investmentPeriod, String interestTopic,
		EtfSearchResult search) {
		Optional<RecommendationRiskProfile> profile = riskProfileService.forGuest(profileType, investmentPeriod,
			interestTopic);
		if (profile.isEmpty()) {
			return card(profile, SimilarityScores.noInterestEtf(), List.of());
		}
		return card(profile, SimilarityScores.noInterestEtf(), candidates(profile, Set.of(), search));
	}

	/**
	 * 테스트 결과 페이지의 유형 기반 후보 (MVP-T05). 회원·비회원 모두 화면에 보이는 결과의 세 값(유형 코드, 투자 기간, 관심 분야)을 보낸다.
	 * 계정 결과와 관심 ETF, 유사도는 읽지 않고 성향 점수로만 정렬한다. 카드 제외 규칙과 카드 안전 필터는 AI 추천 카드와 같다.
	 *
	 * @throws com.ssafy.etf.global.exception.BusinessException 일부만 보냈거나 허용되지 않은 값이면 {@code INVALID_INPUT}. 컨트롤러는
	 *     세 값을 필수로 받으므로 값이 하나도 없는 경우는 직접 부르는 쪽을 위한 방어다
	 */
	@Transactional(readOnly = true)
	public TestResultEtfCandidatesResponse forTestResult(String profileType, String investmentPeriod,
		String interestTopic) {
		Optional<RecommendationRiskProfile> profile = riskProfileService.forGuest(profileType, investmentPeriod,
			interestTopic);
		if (profile.isEmpty()) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "테스트 결과 값을 보내야 합니다.");
		}
		return new TestResultEtfCandidatesResponse(
			card(profile, SimilarityScores.noInterestEtf(), candidates(profile, Set.of(), null)).items());
	}

	/**
	 * 상장 ETF 중 이미 관심 등록한 ETF 자체와 카드 필수값·카드 안전 필터에 걸리는 ETF를 뺀다. 검색 중이면 좁힌 ETF만 남긴다.
	 * 종목코드가 비거나 겹치면 하나만 남긴다
	 */
	private List<AiRecommendationCardCandidate> candidates(Optional<RecommendationRiskProfile> profile,
		Set<String> interestTickers, EtfSearchResult search) {
		OptionalInt riskLimit = profile.map(present -> OptionalInt.of(present.riskLimit()))
			.orElseGet(OptionalInt::empty);
		// 수집 배치와 같은 거래일 달력(주말·market_holiday 제외)으로 기대 기준일과 거래일 수를 센다
		TradingCalendar calendar = tradingCalendarService.calendar();
		CardSafetyFilter filter = new CardSafetyFilter(riskLimit, calendar.expectedBaseDate(clock.instant()), calendar);
		// null이면 좁히지 않는다(검색어 없음, 자연어 검색의 OTHER 등)
		Set<String> narrowed = search == null || search.matches() == null ? null
			: search.matches().stream().map(EtfSearchMatch::getTicker).collect(Collectors.toSet());
		Map<String, AiRecommendationCardCandidate> byTicker = new LinkedHashMap<>();
		for (AiRecommendationCardCandidate candidate : cardMapper.findCandidates()) {
			if (candidate.ticker() != null && !interestTickers.contains(candidate.ticker())
				&& (narrowed == null || narrowed.contains(candidate.ticker())) && filter.passes(candidate)) {
				byTicker.putIfAbsent(candidate.ticker(), candidate);
			}
		}
		return List.copyOf(byTicker.values());
	}

	private AiRecommendationCardResponse card(Optional<RecommendationRiskProfile> profile,
		SimilarityScores similarity, List<AiRecommendationCardCandidate> candidates) {
		Map<String, AiRecommendationCardCandidate> byTicker = new HashMap<>();
		candidates.forEach(candidate -> byTicker.put(candidate.ticker(), candidate));
		RecommendationRanking ranking = RecommendationRanking.rank(profile, similarity,
			candidates.stream().map(AiRecommendationCardService::toRankingCandidate).toList());
		List<AiRecommendationCardCandidate> top = ranking.scores()
			.stream()
			.limit(CARD_SIZE)
			.map(score -> byTicker.get(score.ticker()))
			.toList();
		Map<String, List<String>> holdings = topHoldings(
			top.stream().map(AiRecommendationCardCandidate::ticker).toList());
		List<AiRecommendationCardItem> items = top.stream()
			.map(candidate -> toItem(candidate, holdings.getOrDefault(candidate.ticker(), List.of())))
			.toList();
		return new AiRecommendationCardResponse(ranking.hasRecommendationFactor(), profile.isPresent(),
			ranking.similarityStatus(), items);
	}

	private Map<String, List<String>> topHoldings(Collection<String> tickers) {
		if (tickers.isEmpty()) {
			return Map.of();
		}
		Map<String, List<String>> result = new HashMap<>();
		for (AiRecommendationCardHolding holding : cardMapper.findHoldings(tickers)) {
			List<String> names = result.computeIfAbsent(holding.ticker(), ticker -> new ArrayList<>());
			if (holding.name() != null && names.size() < CARD_SIZE) {
				names.add(holding.name());
			}
		}
		return result;
	}

	private static RecommendationCandidate toRankingCandidate(AiRecommendationCardCandidate candidate) {
		return new RecommendationCandidate(candidate.ticker(), candidate.netAssets(),
			new ProfileScoreEtf(candidate.name(), candidate.riskLevel(), candidate.isMarketRepresentative(),
				themes(candidate.ticker(), candidate.themes()), candidate.distributionFrequency()));
	}

	/** 테마 JSON 배열. 비었거나 읽을 수 없으면 {@code null}(미확인)로 보고 관심 분야 조건을 불충족으로 둔다 (MVP-L03) */
	private static List<String> themes(String ticker, String json) {
		if (json == null) {
			return null;
		}
		try {
			return Arrays.stream(JSON.readValue(json, String[].class)).filter(Objects::nonNull).toList();
		} catch (RuntimeException exception) {
			log.warn("테마 JSON을 읽지 못해 미확인으로 본다: ticker={}", ticker, exception);
			return null;
		}
	}

	private static AiRecommendationCardItem toItem(AiRecommendationCardCandidate candidate, List<String> topHoldings) {
		return new AiRecommendationCardItem(candidate.ticker(), candidate.name(),
			EtfRowValues.ratio(candidate.totalFee()),
			candidate.riskLevel(), candidate.assetClass(), candidate.region(), topHoldings,
			candidate.cardDataBaseDate(), EtfRowValues.missingReasons(candidate.riskLevel(), null));
	}
}
