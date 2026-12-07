-- 더미 회원과 게시글 (ADR 0031). dummy 프로필에서만 적용된다
-- repeatable 마이그레이션이라 파일이 바뀌면 다시 적용된다. 다시 적용돼도 겹치지 않게 id를 정해 두고 덮어쓴다
-- 개발자가 더미 DB에서 가입한 회원과 겹치지 않게 id는 900001부터 쓰고, 닉네임에는 가입 규칙이 막는 _를 넣는다
-- 실제 사람·종목 정보를 쓰지 않는다

INSERT INTO member (id, nickname, role, terms_version, terms_agreed_at, created_at, updated_at)
VALUES (900001, '더미_회원1', 'USER', 'dummy', '2026-12-01 00:00:00', '2026-12-01 00:00:00', '2026-12-01 00:00:00'),
       (900002, '더미_회원2', 'USER', 'dummy', '2026-12-01 00:00:00', '2026-12-01 00:00:00', '2026-12-01 00:00:00')
AS d
ON DUPLICATE KEY UPDATE nickname        = d.nickname,
                        role            = d.role,
                        terms_version   = d.terms_version,
                        terms_agreed_at = d.terms_agreed_at,
                        updated_at      = d.updated_at;

INSERT INTO post (id, member_id, title, content, etf_ticker, created_at)
VALUES (900001, 900001, '더미 게시글 1', '더미 DB에서 커뮤니티 목록을 보기 위한 글입니다.', NULL, '2026-12-01 09:00:00'),
       (900002, 900002, '더미 게시글 2', '작성자가 다른 더미 글입니다.', NULL, '2026-12-02 09:00:00')
AS d
ON DUPLICATE KEY UPDATE member_id  = d.member_id,
                        title      = d.title,
                        content    = d.content,
                        etf_ticker = d.etf_ticker,
                        created_at = d.created_at,
                        updated_at = NULL,
                        deleted_at = NULL;
