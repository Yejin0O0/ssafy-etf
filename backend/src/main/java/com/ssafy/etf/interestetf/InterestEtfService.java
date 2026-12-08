package com.ssafy.etf.interestetf;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.etf.EtfErrorCode;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberErrorCode;

/**
 * 관심 ETF 추가·해제 (MVP-W01·W02). 같은 회원의 변경은 회원 행을 잠가 한 번에 하나씩 처리한다(BE 컨벤션 동시성).
 */
@Service
public class InterestEtfService {

	/** 회원당 관심 ETF 최대 개수 */
	static final int LIMIT = 30;

	private final InterestEtfMapper interestEtfMapper;
	private final InterestEtfListMapper interestEtfListMapper;
	private final Clock clock;

	public InterestEtfService(InterestEtfMapper interestEtfMapper, InterestEtfListMapper interestEtfListMapper,
		Clock clock) {
		this.interestEtfMapper = interestEtfMapper;
		this.interestEtfListMapper = interestEtfListMapper;
		this.clock = clock;
	}

	/** 회원의 관심 ETF를 상장 여부와 등록 시각으로 정렬해 조회한다. */
	@Transactional(readOnly = true)
	public InterestEtfListResponse list(long memberId) {
		return new InterestEtfListResponse(interestEtfListMapper.findByMember(memberId, LIMIT).stream()
			.map(InterestEtfListItem::from).toList(), interestEtfListMapper.findPublishedBaseDate());
	}

	/**
	 * 관심 ETF에 추가한다. 이미 찜했으면 처음 찜한 시각 그대로 성공한다(멱등). 상장폐지 ETF도 받는다.
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public InterestEtf add(long memberId, String ticker) {
		ensureEtfExists(ticker);
		lockMember(memberId);
		Optional<InterestEtf> existing = interestEtfMapper.findAddedAt(memberId, ticker)
			.map(addedAt -> new InterestEtf(ticker, addedAt.toInstant(ZoneOffset.UTC)));
		if (existing.isPresent()) {
			return existing.get();
		}
		if (interestEtfMapper.countByMember(memberId) >= LIMIT) {
			throw new BusinessException(InterestEtfErrorCode.INTEREST_ETF_LIMIT_EXCEEDED,
				"관심 ETF는 " + LIMIT + "개까지 담을 수 있습니다.");
		}
		InterestEtf added = new InterestEtf(ticker, clock.instant().truncatedTo(ChronoUnit.MICROS));
		interestEtfMapper.insert(memberId, ticker, LocalDateTime.ofInstant(added.addedAt(), ZoneOffset.UTC));
		return added;
	}

	/**
	 * 관심 ETF에서 해제한다. 찜하지 않은 ETF여도 성공한다(멱등).
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public void remove(long memberId, String ticker) {
		ensureEtfExists(ticker);
		lockMember(memberId);
		interestEtfMapper.delete(memberId, ticker);
	}

	private void lockMember(long memberId) {
		if (!interestEtfMapper.lockMember(memberId)) {
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다.");
		}
	}

	private void ensureEtfExists(String ticker) {
		if (!interestEtfMapper.existsEtf(ticker)) {
			throw new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "ETF 기본 데이터에 없는 종목코드입니다.");
		}
	}
}
