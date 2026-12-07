-- 회원·로그인 수단·로그인 family·Refresh 토큰 (ERD '인증 관련 테이블', 인증 설계 02·03절)
-- 탈퇴는 완전 삭제라 회원을 참조하는 행은 ON DELETE CASCADE로 함께 지운다.

CREATE TABLE member (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    -- 영문 대소문자를 무시하고 겹치지 않게 대소문자 무시(_ci) 정렬로 UNIQUE를 건다 (MVP-A01)
    nickname        VARCHAR(10)  NOT NULL COLLATE utf8mb4_0900_as_ci,
    role            VARCHAR(10)  NOT NULL,
    terms_version   VARCHAR(20)  NOT NULL,
    terms_agreed_at DATETIME(6)  NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_nickname UNIQUE (nickname)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_cs;

CREATE TABLE local_account (
    member_id     BIGINT        NOT NULL,
    -- 정규화한 이메일 (앞뒤 공백 제거, 소문자)
    email         VARCHAR(254)  NOT NULL,
    password_hash VARCHAR(100)  NOT NULL,
    created_at    DATETIME(6)   NOT NULL,
    PRIMARY KEY (member_id),
    CONSTRAINT uk_local_account_email UNIQUE (email),
    CONSTRAINT fk_local_account_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_cs;

CREATE TABLE social_account (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    member_id        BIGINT       NOT NULL,
    provider         VARCHAR(20)  NOT NULL,
    provider_user_id VARCHAR(64)  NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_social_account_provider_user UNIQUE (provider, provider_user_id),
    CONSTRAINT fk_social_account_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_cs;

CREATE TABLE login_session (
    family_id  CHAR(36)     NOT NULL,
    member_id  BIGINT       NOT NULL,
    revoked_at DATETIME(6)  NULL,
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (family_id),
    CONSTRAINT fk_login_session_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_cs;

CREATE TABLE refresh_token (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    member_id  BIGINT       NOT NULL,
    family_id  CHAR(36)     NOT NULL,
    -- 토큰 원문 대신 SHA-256 해시(16진수 64자)를 저장한다
    token_hash CHAR(64)     NOT NULL,
    used_at    DATETIME(6)  NULL,
    expires_at DATETIME(6)  NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_refresh_token_hash UNIQUE (token_hash),
    INDEX idx_refresh_token_family (family_id),
    INDEX idx_refresh_token_expires_at (expires_at),
    CONSTRAINT fk_refresh_token_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE,
    CONSTRAINT fk_refresh_token_session FOREIGN KEY (family_id) REFERENCES login_session (family_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_as_cs;
