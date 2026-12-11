-- 비밀번호 재설정 링크의 증표 (ERD '2. 인증 보조' password_reset_token, MVP-A04, Issue #115)
-- 증표는 원문 대신 SHA-256 해시(hex 64자)로 둔다. 새로 요청하면 그 회원의 이전 행을 지워 이전 링크가 무효가 된다
CREATE TABLE password_reset_token (
	id         BIGINT      NOT NULL AUTO_INCREMENT,
	member_id  BIGINT      NOT NULL,
	token_hash CHAR(64)    NOT NULL,
	-- created_at + 30분
	expires_at DATETIME(6) NOT NULL,
	-- 재설정한 시각. 쓴 링크는 다시 쓰지 않는다
	used_at    DATETIME(6) NULL,
	-- 같은 회원의 재요청 1분 간격을 이 값으로 본다
	created_at DATETIME(6) NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_password_reset_token_hash (token_hash),
	KEY idx_password_reset_token_member (member_id),
	KEY idx_password_reset_token_expires (expires_at),
	CONSTRAINT fk_password_reset_token_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);
