package com.ssafy.etf.riskprofile;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.support.ApiSliceTest;

/**
 * 공유 링크 (MVP-T08·T09). /share/{code}는 링크 미리보기용 OG 메타 HTML을 주고 FE 공유 화면으로 넘긴다.
 */
@ApiSliceTest(ShareLinkController.class)
@Import(RiskProfileConfig.class)
@TestPropertySource(properties = "etf.share.base-url=" + ShareLinkControllerTest.BASE)
class ShareLinkControllerTest {

	static final String BASE = "http://localhost:5173";

	@Autowired
	private MockMvc mockMvc;

	@Test
	@DisplayName("알려진 유형이면 그 유형 이름이 담긴 OG 제목, 유형 한마디인 OG 설명, 유형 이미지 HTML을 준다")
	void ogMetaForKnownType() throws Exception {
		mockMvc.perform(get("/share/S-M-I").param("period", "lt1y").param("topic", "ai").param("ref", "share"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
			.andExpect(content().string(containsString(
				"<meta property=\"og:title\" content=\"나는 차곡차곡 수집가래!\">")))
			.andExpect(content().string(containsString(
				"<meta property=\"og:description\" content=\"조금씩, 고르게, 꼬박꼬박 모아요\">")))
			.andExpect(content().string(containsString(
				"<meta property=\"og:image\" content=\"" + BASE + "/og/S-M-I.png\">")));
	}

	@Test
	@DisplayName("다른 유효 유형은 그 유형의 한마디를 OG 설명으로 준다 (테스트 콘텐츠 3절)")
	void ogDescriptionForAnotherKnownType() throws Exception {
		mockMvc.perform(get("/share/D-T-G"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString(
				"<meta property=\"og:description\" content=\"끌리는 분야에 담아 크게 키워요\">")));
	}

	@Test
	@DisplayName("쿼리를 유지한 채 /test/shared/{code}로 넘긴다")
	void redirectKeepsKnownQuery() throws Exception {
		String target = "/test/shared/S-M-I?period=lt1y&amp;topic=ai&amp;ref=share";
		mockMvc.perform(get("/share/S-M-I").param("period", "lt1y").param("topic", "ai").param("ref", "share"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString(
				"<meta http-equiv=\"refresh\" content=\"0;url=" + target + "\">")))
			.andExpect(content().string(containsString("<a href=\"" + target + "\">")));
	}

	@Test
	@DisplayName("코드 표에 없는 period·topic·ref는 HTML과 이동할 주소에서 뺀다")
	void unknownQueryDropped() throws Exception {
		mockMvc.perform(get("/share/D-T-G").param("period", "10y").param("topic", "bio").param("ref", "kakao"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("content=\"0;url=/test/shared/D-T-G\"")))
			.andExpect(content().string(not(containsString("10y"))))
			.andExpect(content().string(not(containsString("bio"))))
			.andExpect(content().string(not(containsString("kakao"))));
	}

	@Test
	@DisplayName("잘못된 유형 코드면 서비스 기본 OG를 주고 /test로 넘기며, 그 코드는 HTML에 없다")
	void unknownCodeFallsBackToStart() throws Exception {
		mockMvc.perform(get("/share/X-Y-Z").param("period", "lt1y"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("content=\"0;url=/test\"")))
			.andExpect(content().string(containsString(
				"<meta property=\"og:description\" content=\"11문항 &middot; 약 2분. 로그인 없이 내 투자 스타일을 알아봐요.\">")))
			.andExpect(content().string(containsString(
				"<meta property=\"og:image\" content=\"" + BASE + "/og/default.png\">")))
			.andExpect(content().string(not(containsString("X-Y-Z"))))
			.andExpect(content().string(not(containsString("lt1y"))));
	}

	@Test
	@DisplayName("주소에 넣은 스크립트·따옴표가 HTML에 그대로 나오지 않는다 (반사형 XSS)")
	void reflectedValuesNeverAppearRaw() throws Exception {
		mockMvc.perform(get("/share/{code}", "S-M-I\"><svg onload=alert(1)>")
			.param("period", "\"><img src=x onerror=alert(1)>")
			.param("ref", "share\"><script>"))
			.andExpect(status().isOk())
			.andExpect(content().string(not(containsString("<script"))))
			.andExpect(content().string(not(containsString("onerror"))))
			.andExpect(content().string(not(containsString("<img"))))
			.andExpect(content().string(not(containsString("<svg"))));
	}

	@Test
	@DisplayName("/share는 /api 밖이고 로그인 없이 열린다")
	void shareIsPublic() throws Exception {
		mockMvc.perform(get("/share/D-M-G"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("오래가는 여행자")));
	}
}
