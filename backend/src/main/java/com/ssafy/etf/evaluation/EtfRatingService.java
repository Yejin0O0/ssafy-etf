package com.ssafy.etf.evaluation;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.etf.EtfErrorCode;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberErrorCode;

/**
 * ETF 평가 남기기·결과 보기 (MVP-D08·D09). 평가는 원하는 최종 상태를 보내는 멱등 요청이고, 같은 회원의 요청은 회원 행을 잠가 한 번에
 * 하나씩 처리한다(BE 컨벤션 동시성). 평가는 추천 점수에 영향을 주지 않으므로 추천 패키지는 이 패키지를 쓰지 않는다.
 */
@Service
public class EtfRatingService {

	private static final String DELISTED = "DELISTED";

	private final EtfRatingMapper mapper;
	private final Clock clock;

	public EtfRatingService(EtfRatingMapper mapper, Clock clock) {
		this.mapper = mapper;
		this.clock = clock;
	}

	/**
	 * 평가 결과를 조회한다. 평가 수와 좋아요 수는 실제 평가에 시연용 예시 평가를 더한다.
	 *
	 * @param memberId 로그인한 회원. 비회원이면 {@code null}이고 내 평가도 null이다
	 */
	@Transactional(readOnly = true)
	public EtfRatingResponse get(String ticker, Long memberId) {
		ensureEtfExists(ticker);
		return result(ticker, memberId);
	}

	/**
	 * 원하는 최종 상태로 맞춘다. 같은 요청을 다시 보내도 결과가 같다. 평가 없음은 행을 지운다.
	 * 상장폐지 ETF는 어떤 요청이든 거절하고 기존 평가 행을 지우지 않는다.
	 *
	 * @throws BusinessException 없는 종목코드면 {@code ETF_NOT_FOUND}, 상장폐지면 {@code ETF_DELISTED}, 회원이 없으면
	 *         {@code MEMBER_NOT_FOUND}
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public EtfRatingResponse put(long memberId, String ticker, EtfRatingChoice choice) {
		if (DELISTED.equals(ensureEtfExists(ticker))) {
			throw new BusinessException(EtfErrorCode.ETF_DELISTED, "상장폐지 ETF는 평가할 수 없습니다.");
		}
		if (!mapper.lockMember(memberId)) {
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다.");
		}
		EtfRating rating = choice.toRating();
		if (rating == null) {
			mapper.delete(memberId, ticker);
		} else {
			mapper.upsert(memberId, ticker, rating,
				LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC));
		}
		return result(ticker, memberId);
	}

	private EtfRatingResponse result(String ticker, Long memberId) {
		EtfRatingCountRow real = mapper.countRatings(ticker);
		var demo = mapper.findDemoCounts(ticker);
		EtfRatingCountRow total = demo.map(real::plus).orElse(real);
		EtfRating mine = memberId == null ? null : mapper.findRating(memberId, ticker).orElse(null);
		return new EtfRatingResponse(total.total(), total.likeCount(), demo.isPresent(), mine);
	}

	/** 상장 상태를 돌려준다. 없는 종목코드면 {@code ETF_NOT_FOUND}다 */
	private String ensureEtfExists(String ticker) {
		String listingStatus = mapper.findListingStatus(ticker);
		if (listingStatus == null) {
			throw new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "종목코드 " + ticker + "인 ETF가 없습니다.");
		}
		return listingStatus;
	}
}
