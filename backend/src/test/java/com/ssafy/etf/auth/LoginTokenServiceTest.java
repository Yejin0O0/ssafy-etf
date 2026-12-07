package com.ssafy.etf.auth;

import static com.ssafy.etf.auth.AccessTokenProviderTest.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.MutableClock;

/**
 * Refresh Rotation 판단 (인증 설계 03).
 */
@ExtendWith(MockitoExtension.class)
class LoginTokenServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-07T00:00:00Z");
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
	private static final String REFRESH = "refresh-token-value";

	@Mock
	private RefreshTokenStore store;

	private final MutableClock clock = new MutableClock(NOW);
	private LoginTokenService service;

	@BeforeEach
	void setUp() {
		AccessTokenProvider provider = new AccessTokenProvider(new JwtProperties(
			"test-only-jwt-secret-0123456789abcdef"), clock);
		service = new LoginTokenService(store, provider, clock);
	}

	@Test
	@DisplayName("로그인하면 새 로그인 묶음을 만들고 Refresh는 해시로 7일 만료로 저장한다")
	void issuesTokensInNewFamily() {
		LoginTokens tokens = service.issue(1L, MemberRole.USER);

		ArgumentCaptor<String> familyId = ArgumentCaptor.forClass(String.class);
		then(store).should().createFamily(familyId.capture(), eq(1L), eq(NOW));
		then(store).should().save(1L, familyId.getValue(), RefreshTokenHash.of(tokens.refreshToken()),
			NOW.plus(Duration.ofDays(7)), NOW);
		assertThat(RefreshTokenHash.of(tokens.refreshToken())).isNotEqualTo(tokens.refreshToken()).hasSize(64);
		assertThat(tokens.accessToken()).isNotBlank();
	}

	@Test
	@DisplayName("정상 재발급은 이전 Refresh를 사용 처리하고 같은 묶음에 새 Refresh를 저장한다")
	void rotatesRefreshToken() {
		givenStored(null, NOW.plus(Duration.ofDays(1)), false);

		LoginTokens tokens = service.refresh(REFRESH);

		then(store).should().markUsed(10L, NOW);
		then(store).should().save(1L, FAMILY_ID, RefreshTokenHash.of(tokens.refreshToken()),
			NOW.plus(Duration.ofDays(7)), NOW);
		assertThat(tokens.refreshToken()).isNotEqualTo(REFRESH);
	}

	@Test
	@DisplayName("Refresh 쿠키가 없거나 모르는 토큰이면 AUTH_REFRESH_INVALID")
	void rejectsMissingOrUnknownRefresh() {
		given(store.findForUpdate(RefreshTokenHash.of(REFRESH))).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.refresh(null)).satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
		assertThatThrownBy(() -> service.refresh(" ")).satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
		assertThatThrownBy(() -> service.refresh(REFRESH)).satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
	}

	@Test
	@DisplayName("만료됐거나 끝난 묶음의 Refresh는 AUTH_REFRESH_INVALID")
	void rejectsExpiredOrRevokedRefresh() {
		givenStored(null, NOW, false);
		assertThatThrownBy(() -> service.refresh(REFRESH)).satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));

		givenStored(null, NOW.plus(Duration.ofDays(1)), true);
		assertThatThrownBy(() -> service.refresh(REFRESH)).satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_INVALID));
		then(store).should(never()).markUsed(anyLong(), any());
	}

	@Test
	@DisplayName("사용한 지 10초 안에 다시 오면 AUTH_REFRESH_RETRY이고 묶음을 끝내지 않는다")
	void asksRetryWithinGracePeriod() {
		givenStored(NOW.minusSeconds(9), NOW.plus(Duration.ofDays(1)), false);

		assertThatThrownBy(() -> service.refresh(REFRESH)).satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_RETRY));
		then(store).should(never()).revokeFamily(anyString(), any());
		then(store).should(never()).save(anyLong(), anyString(), anyString(), any(), any());
	}

	@Test
	@DisplayName("사용한 지 10초 이상 지나 다시 오면 그 묶음만 끝내고 AUTH_REFRESH_REUSED")
	void revokesFamilyOnReuse() {
		givenStored(NOW.minusSeconds(10), NOW.plus(Duration.ofDays(1)), false);

		assertThatThrownBy(() -> service.refresh(REFRESH)).satisfies(hasCode(AuthErrorCode.AUTH_REFRESH_REUSED));
		then(store).should().revokeFamily(FAMILY_ID, NOW);
		then(store).should(never()).revokeAllFamilies(anyLong(), any());
	}

	@Test
	@DisplayName("끝난 묶음의 Access는 유효기간이 남아도 AUTH_TOKEN_INVALID")
	void rejectsAccessOfInactiveFamily() {
		String access = service.issue(1L, MemberRole.USER).accessToken();
		given(store.isFamilyActive(anyString(), eq(1L))).willReturn(false);

		assertThatThrownBy(() -> service.authenticate(access)).satisfies(hasCode(AuthErrorCode.AUTH_TOKEN_INVALID));
	}

	private void givenStored(Instant usedAt, Instant expiresAt, boolean familyRevoked) {
		given(store.findForUpdate(RefreshTokenHash.of(REFRESH))).willReturn(Optional.of(
			new StoredRefreshToken(10L, 1L, MemberRole.USER, FAMILY_ID, usedAt, expiresAt, familyRevoked)));
	}
}
