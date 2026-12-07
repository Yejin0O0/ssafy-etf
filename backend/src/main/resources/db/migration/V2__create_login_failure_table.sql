-- 로그인 실패 횟수와 잠금 (ERD '1. 인증' login_failure, MVP-A02, Issue #16)
-- 회원과 잇지 않는다. 가입하지 않은 이메일도 같게 센다. email은 정규화한 값이다
CREATE TABLE login_failure (
	email          VARCHAR(320) NOT NULL COLLATE utf8mb4_bin,
	fail_count     INT          NOT NULL,
	-- 5번 연속 실패하면 지금 + 10분. 잠기지 않았으면 NULL
	locked_until   DATETIME(6)  NULL,
	last_failed_at DATETIME(6)  NOT NULL,
	PRIMARY KEY (email),
	KEY idx_login_failure_last_failed (last_failed_at)
);
