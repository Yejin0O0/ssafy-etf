package com.ssafy.etf.datacollect;

/**
 * ETFro 종목 JSON을 한 번 받는다.
 */
public interface EtfroClient {

	/**
	 * @return 응답 본문
	 * @throws EtfroCallException 호출이 실패했을 때. 유형은 {@link EtfroCallException#kind()}
	 */
	String fetch(String ticker);
}
