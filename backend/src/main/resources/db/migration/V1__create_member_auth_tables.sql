-- 회원과 로그인 토큰 테이블 (ERD '1. 인증', 인증 설계 01~03, Issue #11)
-- 시각은 앱의 Clock 값으로 넣고 비교한다. SQL의 NOW()를 쓰지 않는다.

CREATE TABLE member (
	id              BIGINT       NOT NULL AUTO_INCREMENT,
	-- 입력한 그대로 저장한다. 중복은 영문 대소문자를 무시하고 본다(아래 uk_member_nickname)
	nickname        VARCHAR(10)  NOT NULL COLLATE utf8mb4_bin,
	role            VARCHAR(10)  NOT NULL,
	-- 가입 때 동의한 약관 버전과 시각(이용약관·개인정보 수집·이용 한 묶음)
	terms_version   VARCHAR(20)  NOT NULL,
	terms_agreed_at DATETIME(6)  NOT NULL,
	created_at      DATETIME(6)  NOT NULL,
	updated_at      DATETIME(6)  NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_member_nickname ((LOWER(nickname)))
);

-- 이메일 계정. email은 정규화한 값(앞뒤 공백 제거, 영문 소문자)이다
CREATE TABLE local_account (
	member_id     BIGINT       NOT NULL,
	email         VARCHAR(320) NOT NULL COLLATE utf8mb4_bin,
	password_hash VARCHAR(100) NOT NULL,
	created_at    DATETIME(6)  NOT NULL,
	PRIMARY KEY (member_id),
	UNIQUE KEY uk_local_account_email (email),
	CONSTRAINT fk_local_account_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

-- 카카오 계정. 카카오 회원번호로만 알아본다
CREATE TABLE social_account (
	id               BIGINT      NOT NULL AUTO_INCREMENT,
	member_id        BIGINT      NOT NULL,
	provider         VARCHAR(20) NOT NULL,
	provider_user_id VARCHAR(64) NOT NULL COLLATE utf8mb4_bin,
	created_at       DATETIME(6) NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_social_account_provider_user (provider, provider_user_id),
	KEY idx_social_account_member (member_id),
	CONSTRAINT fk_social_account_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

-- 로그인 묶음(family). 인증 요청마다 회원과 활성 여부(revoked_at IS NULL)를 확인한다
CREATE TABLE login_session (
	family_id  CHAR(36)    NOT NULL,
	member_id  BIGINT      NOT NULL,
	revoked_at DATETIME(6) NULL,
	created_at DATETIME(6) NOT NULL,
	PRIMARY KEY (family_id),
	KEY idx_login_session_member (member_id),
	CONSTRAINT fk_login_session_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

-- Refresh 토큰. 원문 대신 SHA-256 해시(hex)를 저장한다
CREATE TABLE refresh_token (
	id         BIGINT      NOT NULL AUTO_INCREMENT,
	member_id  BIGINT      NOT NULL,
	family_id  CHAR(36)    NOT NULL,
	token_hash CHAR(64)    NOT NULL,
	used_at    DATETIME(6) NULL,
	expires_at DATETIME(6) NOT NULL,
	created_at DATETIME(6) NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_refresh_token_hash (token_hash),
	KEY idx_refresh_token_family (family_id),
	KEY idx_refresh_token_expires (expires_at),
	CONSTRAINT fk_refresh_token_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
	CONSTRAINT fk_refresh_token_family FOREIGN KEY (family_id) REFERENCES login_session (family_id) ON DELETE CASCADE
);
