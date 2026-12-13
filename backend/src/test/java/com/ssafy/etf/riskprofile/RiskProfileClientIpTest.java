package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * 쓰기 제한에 쓰는 요청자 IP를 고른다 (MVP-T11 보충, Issue #166).
 */
class RiskProfileClientIpTest {

	@Test
	@DisplayName("Nginx(사설 주소)를 거친 요청은 X-Forwarded-For의 마지막 주소로 센다")
	void usesLastForwardedAddressBehindProxy() {
		MockHttpServletRequest request = request("172.18.0.5");
		request.addHeader("X-Forwarded-For", "10.0.0.1, 203.0.113.10");

		assertThat(RiskProfileClientIp.of(request)).isEqualTo("203.0.113.10");
	}

	@Test
	@DisplayName("로컬 프록시(루프백)를 거친 요청도 X-Forwarded-For의 마지막 주소로 센다")
	void usesForwardedAddressBehindLoopbackProxy() {
		MockHttpServletRequest request = request("127.0.0.1");
		request.addHeader("X-Forwarded-For", "203.0.113.10");

		assertThat(RiskProfileClientIp.of(request)).isEqualTo("203.0.113.10");
	}

	@Test
	@DisplayName("IPv6 사설 주소(fd00::/8)의 프록시를 거친 요청도 X-Forwarded-For의 마지막 주소로 센다")
	void usesForwardedAddressBehindIpv6PrivateProxy() {
		MockHttpServletRequest request = request("fd12:3456::5");
		request.addHeader("X-Forwarded-For", "203.0.113.10");

		assertThat(RiskProfileClientIp.of(request)).isEqualTo("203.0.113.10");
	}

	@Test
	@DisplayName("밖에서 바로 온 요청은 X-Forwarded-For를 무시하고 접속 주소로 센다")
	void ignoresForwardedHeaderFromPublicAddress() {
		MockHttpServletRequest request = request("198.51.100.7");
		request.addHeader("X-Forwarded-For", "203.0.113.10");

		assertThat(RiskProfileClientIp.of(request)).isEqualTo("198.51.100.7");
	}

	@Test
	@DisplayName("프록시를 거쳤어도 X-Forwarded-For가 없거나 비었으면 접속 주소로 센다")
	void fallsBackToRemoteAddressWithoutHeader() {
		MockHttpServletRequest blank = request("172.18.0.5");
		blank.addHeader("X-Forwarded-For", " ");

		assertThat(RiskProfileClientIp.of(request("172.18.0.5"))).isEqualTo("172.18.0.5");
		assertThat(RiskProfileClientIp.of(blank)).isEqualTo("172.18.0.5");
	}

	@ParameterizedTest
	@ValueSource(strings = {",", "203.0.113.10,", "203.0.113.10, "})
	@DisplayName("전달 헤더의 마지막 주소가 비었으면 접속 주소로 센다")
	void fallsBackToRemoteAddressWithoutLastForwardedAddress(String forwardedFor) {
		MockHttpServletRequest request = request("172.18.0.5");
		request.addHeader("X-Forwarded-For", forwardedFor);

		assertThat(RiskProfileClientIp.of(request)).isEqualTo("172.18.0.5");
	}

	private static MockHttpServletRequest request(String remoteAddress) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr(remoteAddress);
		return request;
	}
}
