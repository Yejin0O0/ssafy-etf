-- 투자성향 테스트 (ERD 3절, MVP-T04·T10·T12, Issue #96)
-- - answers는 문항별 답(문항 ID → 선택지 ID) JSON이다.
-- - investment_period·interest_topic은 콘텐츠 문서의 값 그대로다(1년 안 / 1~3년 / 3년+, 반도체 / AI·기술 / 2차전지 / 상관없음).

-- 회원 결과. 회원당 최신 1건이고 다시 하면 덮어쓰며 version을 올린다(MVP-T12). 탈퇴하면 함께 지운다
CREATE TABLE risk_profile_result (
	member_id         BIGINT      NOT NULL,
	profile_type      VARCHAR(5)  NOT NULL,
	investment_period VARCHAR(10) NOT NULL,
	interest_topic    VARCHAR(10) NOT NULL,
	answers           JSON        NOT NULL,
	question_version  INT         NOT NULL,
	completed_at      DATETIME(6) NOT NULL,
	version           BIGINT      NOT NULL,
	PRIMARY KEY (member_id),
	CONSTRAINT fk_risk_profile_result_member FOREIGN KEY (member_id) REFERENCES member (id) ON DELETE CASCADE
);

-- 비회원 임시 결과와 결과 이전 기록(MVP-T12 보충). 이전한 회원이 탈퇴하면 함께 지운다
CREATE TABLE risk_profile_guest_result (
	result_id         CHAR(36)    NOT NULL,
	profile_type      VARCHAR(5)  NOT NULL,
	investment_period VARCHAR(10) NOT NULL,
	interest_topic    VARCHAR(10) NOT NULL,
	answers           JSON        NOT NULL,
	question_version  INT         NOT NULL,
	completed_at      DATETIME(6) NOT NULL,
	created_at        DATETIME(6) NOT NULL,
	claimed_member_id BIGINT      NULL,
	claimed_at        DATETIME(6) NULL,
	PRIMARY KEY (result_id),
	CONSTRAINT fk_risk_profile_guest_result_member FOREIGN KEY (claimed_member_id) REFERENCES member (id)
		ON DELETE CASCADE
);

-- 응답 로그. 완료한 시도마다 1건이고 같은 시도의 재전송은 새 행을 만들지 않는다(MVP-T04 보충·T10).
-- result_id는 비회원 임시 결과의 ID(회원이면 NULL)이고, 임시 결과는 24시간 뒤 지워지므로 FK로 잇지 않는다.
-- 재전송은 첫 채점 값(profile_type·investment_period·interest_topic·risk_limit)을 그대로 돌려준다(문항이 바뀌어도 같다).
-- 탈퇴하면 member_id만 비운다. 프로젝트 기간 동안 지우지 않는다
CREATE TABLE risk_profile_response_log (
	id                BIGINT      NOT NULL AUTO_INCREMENT,
	attempt_id        CHAR(36)    NOT NULL,
	member_id         BIGINT      NULL,
	result_id         CHAR(36)    NULL,
	answers           JSON        NOT NULL,
	profile_type      VARCHAR(5)  NOT NULL,
	investment_period VARCHAR(10) NOT NULL,
	interest_topic    VARCHAR(10) NOT NULL,
	risk_limit        TINYINT     NOT NULL,
	question_version  INT         NOT NULL,
	entry_path        VARCHAR(10) NOT NULL,
	channel           VARCHAR(10) NULL,
	created_at        DATETIME(6) NOT NULL,
	PRIMARY KEY (id),
	UNIQUE KEY uk_risk_profile_response_log_attempt (attempt_id),
	CONSTRAINT fk_risk_profile_response_log_member FOREIGN KEY (member_id) REFERENCES member (id)
		ON DELETE SET NULL
);
