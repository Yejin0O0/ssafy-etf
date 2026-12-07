-- 커뮤니티 게시글·댓글 테이블 (ERD 6절, MVP-C01~C10)
-- 작성자가 탈퇴하면 member_id를 NULL로 둔다 (ON DELETE SET NULL)

CREATE TABLE IF NOT EXISTS post
(
    id         BIGINT         NOT NULL AUTO_INCREMENT,
    member_id  BIGINT,
    title      VARCHAR(50)    NOT NULL,
    content    VARCHAR(2000)  NOT NULL,
    etf_ticker VARCHAR(6),
    created_at DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6),
    deleted_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_post_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE SET NULL,
    INDEX idx_post_created (created_at DESC, id DESC),
    INDEX idx_post_etf (etf_ticker)
);

CREATE TABLE IF NOT EXISTS comment
(
    id         BIGINT         NOT NULL AUTO_INCREMENT,
    post_id    BIGINT         NOT NULL,
    member_id  BIGINT,
    content    VARCHAR(500)   NOT NULL,
    created_at DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6),
    deleted_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_comment_post   FOREIGN KEY (post_id)   REFERENCES post   (id),
    CONSTRAINT fk_comment_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE SET NULL,
    INDEX idx_comment_post_deleted (post_id, deleted_at)
);
