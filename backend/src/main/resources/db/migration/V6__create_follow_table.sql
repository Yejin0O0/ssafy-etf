-- 팔로우 관계 (ERD 6절 follow, MVP-C18·A06, Issue #36)
-- 팔로워 수·팔로잉 수는 칼럼으로 두지 않고 이 테이블에서 센다(MVP-C17).
-- 자기 자신 행은 서버가 거절한다. MySQL은 ON DELETE CASCADE FK에 쓰인 칼럼에 CHECK를 걸 수 없어(오류 3823) DB 제약은 두지 않는다.

CREATE TABLE follow (
	follower_id BIGINT      NOT NULL,
	followee_id BIGINT      NOT NULL,
	created_at  DATETIME(6) NOT NULL,
	-- 같은 팔로우는 한 행. 팔로잉 목록은 이 PK 앞부분으로 읽는다
	PRIMARY KEY (follower_id, followee_id),
	-- 팔로워 목록(팔로우한 시각 최신순)
	KEY idx_follow_followee_created (followee_id, created_at),
	-- 탈퇴하면 그 회원이 한 팔로우와 그 회원을 향한 팔로우를 함께 지운다(MVP-A06)
	CONSTRAINT fk_follow_follower FOREIGN KEY (follower_id) REFERENCES member (id) ON DELETE CASCADE,
	CONSTRAINT fk_follow_followee FOREIGN KEY (followee_id) REFERENCES member (id) ON DELETE CASCADE
);
