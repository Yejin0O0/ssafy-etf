-- 이메일 인증 코드와 가입용 인증 증표 (ERD '2. 인증 보조' email_verification, MVP-A01, Issue #19)
-- 회원과 잇지 않는다. email은 정규화한 값이고 이메일마다 한 행이다. 다시 보내면 행을 덮어써 이전 코드와 증표가 무효가 된다
-- 코드와 증표는 원문 대신 SHA-256 해시(hex 64자)로 둔다
CREATE TABLE email_verification (
	email            VARCHAR(320) NOT NULL COLLATE utf8mb4_bin,
	code_hash        CHAR(64)     NOT NULL,
	-- 바로 전에 보낸 코드. 사용자가 이전 메일의 코드를 넣으면 틀림(400)이 아니라 무효(410)로 답하려고 둔다
	previous_code_hash CHAR(64)   NULL,
	-- 이 코드로 틀린 횟수. 5번이면 코드가 무효다
	fail_count       INT          NOT NULL,
	sent_at          DATETIME(6)  NOT NULL,
	-- sent_at + 10분
	expires_at       DATETIME(6)  NOT NULL,
	-- 코드가 맞은 시각. 확인한 코드는 다시 쓰지 않는다
	verified_at      DATETIME(6)  NULL,
	proof_hash       CHAR(64)     NULL,
	-- verified_at + 30분
	proof_expires_at DATETIME(6)  NULL,
	-- 가입이 성공한 트랜잭션에서 적는다
	proof_used_at    DATETIME(6)  NULL,
	PRIMARY KEY (email),
	UNIQUE KEY uk_email_verification_proof (proof_hash)
);
