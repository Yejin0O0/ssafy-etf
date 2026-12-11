package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberDeletion;

class KakaoUnlinkCallbackServiceTest {
	private final MemberDeletion deletion = mock(MemberDeletion.class);

	@Test
	@DisplayName("어드민 키를 설정하지 않았으면 빈 키를 보낸 알림도 UNAUTHORIZED로 거절하고 아무것도 지우지 않는다")
	void rejectsEveryNoticeWhenAdminKeyIsUnset() {
		var service = new KakaoUnlinkCallbackService(properties(""), deletion);
		for (String header : new String[] {"KakaoAK ", "KakaoAK", null}) {
			BusinessException ex = catchThrowableOfType(BusinessException.class,
				() -> service.handle(header, "7400901"));
			assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.UNAUTHORIZED);
		}
		then(deletion).shouldHaveNoInteractions();
	}

	private static KakaoProperties properties(String adminKey) {
		return new KakaoProperties("", "", "", "", "", "", adminKey, "");
	}
}
