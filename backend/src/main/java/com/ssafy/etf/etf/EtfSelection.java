package com.ssafy.etf.etf;

import org.springframework.stereotype.Service;

/**
 * 사용자가 지금 새로 고를 수 있는 ETF인지 판단한다. 없는 종목코드와 상장폐지 ETF는 고를 수 없다.
 * 커뮤니티 글의 ETF 태그(MVP-C03·C04)가 이 판단을 쓴다(BE 컨벤션 도메인 표).
 */
@Service
public class EtfSelection {

	private final EtfListMapper etfListMapper;

	public EtfSelection(EtfListMapper etfListMapper) {
		this.etfListMapper = etfListMapper;
	}

	/**
	 * 지금 고를 수 있는지 최신 커밋 상태로 보고, 고를 수 있으면 호출한 트랜잭션이 끝날 때까지 상장폐지 변경을 막는다.
	 * 확인과 저장 사이에 상장폐지되어 상장폐지 태그가 새로 저장되지 않게 저장과 같은 트랜잭션에서 부른다.
	 */
	public boolean isSelectable(String ticker) {
		return etfListMapper.lockListed(ticker);
	}
}
