package com.ssafy.etf.riskprofile;

import java.net.Inet6Address;
import java.net.InetAddress;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 지표 이벤트 쓰기 제한에 쓰는 요청자 IP (MVP-T11 보충). 배포에서는 Nginx가 앞에 있어 접속 주소가 Nginx 컨테이너다(ADR 0007).
 * <p>
 * 전역 {@code server.forward-headers-strategy}는 바꾸지 않는다. 로그인 리다이렉트 주소 계산 등 다른 기능까지 영향을 받기 때문이다.
 */
final class RiskProfileClientIp {

	static final String FORWARDED_FOR = "X-Forwarded-For";

	private RiskProfileClientIp() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * 접속 주소가 사설·루프백(우리 프록시)이면 {@code X-Forwarded-For}의 마지막 주소를 쓴다. 마지막 주소는 프록시가 직접 붙인 값이라
	 * 요청자가 바꿀 수 없다. 밖에서 바로 온 요청의 헤더는 꾸밀 수 있어 무시한다.
	 */
	static String of(HttpServletRequest request) {
		String remoteAddress = request.getRemoteAddr();
		String forwardedFor = request.getHeader(FORWARDED_FOR);
		if (forwardedFor == null || forwardedFor.isBlank() || !isProxy(remoteAddress)) {
			return remoteAddress;
		}
		String[] addresses = forwardedFor.split(",");
		String last = addresses[addresses.length - 1].strip();
		return last.isEmpty() ? remoteAddress : last;
	}

	private static boolean isProxy(String address) {
		try {
			InetAddress inet = InetAddress.ofLiteral(address);
			return inet.isSiteLocalAddress() || inet.isLoopbackAddress() || isUniqueLocalIpv6(inet);
		} catch (IllegalArgumentException ex) {
			return false;
		}
	}

	/** IPv6 사설 주소(fc00::/7). Docker 네트워크가 IPv6면 Nginx 주소가 여기에 든다 */
	private static boolean isUniqueLocalIpv6(InetAddress inet) {
		return inet instanceof Inet6Address && (inet.getAddress()[0] & 0xFE) == 0xFC;
	}
}
