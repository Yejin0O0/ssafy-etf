package com.ssafy.etf.recommendation;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.ssafy.etf.interestetf.InterestEtfMapper;

/**
 * 회원의 관심 ETF와 후보 ETF의 유사도 점수를 계산한다 (MVP-L04·L05, ADR 0024). 요청 중에는 메모리의 임베딩만 쓰고 임베딩 API를 부르지 않는다.
 */
@Service
public class SimilarityScoreService {

	private final InterestEtfMapper interestEtfMapper;
	private final EtfEmbeddingIndex index;

	public SimilarityScoreService(InterestEtfMapper interestEtfMapper, EtfEmbeddingIndex index) {
		this.interestEtfMapper = interestEtfMapper;
		this.index = index;
	}

	/**
	 * <ul>
	 *   <li>관심 ETF가 없으면 계산하지 않는다.</li>
	 *   <li>임베딩이 없는 관심 ETF는 빼고 계산한다. 하나도 남지 않으면 관심 ETF 반영 대기다.</li>
	 *   <li>후보마다 관심 ETF들과의 점수 중 가장 높은 값을 쓴다. 임베딩이 없는 후보는 결과에서 뺀다.</li>
	 * </ul>
	 * 관심 ETF와 후보 ETF는 같은 임베딩 스냅샷으로 비교한다. 계산 중에 임베딩을 다시 읽어도 두 묶음이 섞이지 않는다.
	 * 상장폐지 ETF나 이미 관심 등록한 ETF를 후보에서 빼는 일은 AI 추천 카드(MVP-L06)가 한다.
	 *
	 * @param candidateTickers 점수를 매길 후보 ETF 종목코드
	 */
	public SimilarityScores calculate(long memberId, Collection<String> candidateTickers) {
		List<String> interestTickers = interestEtfMapper.findTickers(memberId);
		if (interestTickers.isEmpty()) {
			return SimilarityScores.noInterestEtf();
		}
		EtfEmbeddingIndex.Snapshot embeddings = index.snapshot();
		List<float[]> interestVectors = interestTickers.stream().map(embeddings::find).flatMap(Optional::stream)
			.toList();
		if (interestVectors.isEmpty()) {
			return SimilarityScores.interestEtfPending();
		}
		Map<String, SimilarityScore> scores = new HashMap<>();
		for (String ticker : candidateTickers) {
			embeddings.find(ticker).ifPresent(candidate -> scores.put(ticker, closest(candidate, interestVectors)));
		}
		return new SimilarityScores(SimilarityStatus.REFLECTED, scores);
	}

	private static SimilarityScore closest(float[] candidate, List<float[]> interestVectors) {
		double best = Double.NEGATIVE_INFINITY;
		for (float[] interest : interestVectors) {
			best = Math.max(best, SimilarityScore.cosine(candidate, interest));
		}
		return SimilarityScore.fromCosine(best);
	}
}
