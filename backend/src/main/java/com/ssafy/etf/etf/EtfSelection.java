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

	public boolean isSelectable(String ticker) {
		return etfListMapper.existsListed(ticker);
	}
}
