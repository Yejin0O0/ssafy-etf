package com.ssafy.etf.auth;

import java.time.Duration;
import java.time.Instant;

/**
 * 이메일 하나의 인증 코드와 인증 증표 (MVP-A01, ERD 2. 인증 보조).
 *
 * @param codeHash 인증 코드의 SHA-256 해시
 * @param previousCodeHash 바로 전에 보낸 코드의 해시. 없으면 {@code null}
 * @param failCount 이 코드로 틀린 횟수
 * @param sentAt 코드를 보낸 시각. 다시 보내기 간격을 여기서 잰다
 * @param expiresAt 코드가 무효가 되는 시각
 * @param verifiedAt 코드가 맞은 시각. 아직이면 {@code null}
 * @param proofExpiresAt 인증 증표가 무효가 되는 시각. 증표가 없으면 {@code null}
 * @param proofUsedAt 인증 증표로 가입한 시각. 아직이면 {@code null}
 */
public record EmailVerification(String codeHash, String previousCodeHash, int failCount, Instant sentAt,
	Instant expiresAt, Instant verifiedAt,
	Instant proofExpiresAt, Instant proofUsedAt) {

	/** 다시 보내기까지 남은 시간. 지금 보낼 수 있으면 0이다 */
	Duration untilResend(Instant now, Duration resendInterval) {
		Duration remaining = Duration.between(now, sentAt.plus(resendInterval));
		return remaining.isNegative() ? Duration.ZERO : remaining;
	}

	/** 아직 맞히지 않았고, 만료되지 않았고, 틀린 횟수가 남은 코드 */
	boolean isCodeUsable(Instant now, int maxFailures) {
		return verifiedAt == null && failCount < maxFailures && now.isBefore(expiresAt);
	}

	boolean matchesCode(String code) {
		return codeHash.equals(SecretHash.of(code));
	}

	/** 다시 보내서 무효가 된 바로 전 코드 */
	boolean matchesPreviousCode(String code) {
		return previousCodeHash != null && previousCodeHash.equals(SecretHash.of(code));
	}

	/** 만료되지 않았고 아직 가입에 쓰지 않은 증표 */
	boolean isProofUsable(Instant now) {
		return proofExpiresAt != null && proofUsedAt == null && now.isBefore(proofExpiresAt);
	}
}
