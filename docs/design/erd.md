# ERD와 테이블 정의

> 원본: 노션 「시스템 설계 · ERD · API」 (2026-12-03 내보내기에서 이전)

> **작성 중.** 지금은 인증 테이블만 정해져 있다. 스키마의 원본은 Flyway 마이그레이션 파일(`backend/src/main/resources/db/migration/`)이 생기면 그쪽으로 옮긴다.

## 인증 관련 테이블

결정 내용과 근거는 [인증 및 보안 설계](auth.md) 를 따른다. 회원 규칙은 [requirements/auth.md](../requirements/auth.md)(MVP-A01~A06)가 기준이다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `member` | `id`, `nickname`, `role`(USER / ADMIN), `created_at`, `updated_at` | 로그인 수단과 무관한 회원 공통 정보. 닉네임 UNIQUE(영문 대소문자 무시, MVP-A01) |
| `local_account` | `member_id`(PK, FK → member), `email`, `password_hash`, `created_at` | `email` UNIQUE. 이메일 회원만 존재 |
| `social_account` | `id`, `member_id`(FK → member), `provider`(KAKAO), `provider_user_id`, `created_at` | UNIQUE(`provider`, `provider_user_id`). 소셜 회원만 존재. 카카오 이메일은 받지 않는다(MVP-A01) |
| `login_session` | `family_id`(PK), `member_id`(FK → member), `revoked_at`(NULL 허용), `created_at` | 로그인별 family 상태. 인증 요청 시 회원·활성 여부 확인. 종료 기록은 기발급 Access의 유효기간 동안 판정 가능해야 함. 하루 한 번 정리: 종료 후 30분이 지난 행과 남은 `refresh_token`이 없는 활성 행을 지운다([auth.md](auth.md) 03절) |
| `refresh_token` | `id`, `member_id`(FK → member), `family_id`(FK → login_session), `token_hash`, `used_at`(NULL 허용), `expires_at`, `created_at` | `token_hash` UNIQUE, `family_id` 인덱스 |

- 탈퇴는 완전 삭제이므로 회원을 참조하는 테이블(로그인 수단, 로그인 family·Refresh 토큰, 관심 ETF, 투자 성향 결과)은 `ON DELETE CASCADE`
- 예외: 테스트 응답 로그(MVP-T10)는 사용자 ID만 지우고 익명 기록으로 남긴다(`ON DELETE SET NULL`). ETF 평가는 집계에서 제외한다(MVP-D08). 커뮤니티 게시글·댓글도 작성자 ID만 지우고 남긴다(`ON DELETE SET NULL`, 아래 커뮤니티 테이블)
- 아직 테이블이 없는 요구사항: 이메일 인증 코드(MVP-A01), 로그인 실패 횟수·잠금(MVP-A02), 비밀번호 재설정 링크(MVP-A04)
- 나중에 계정을 연결할 때는 한 `member`에 `local_account`와 `social_account`를 함께 붙이면 되므로 테이블 구조는 바뀌지 않음

## 커뮤니티 테이블

규칙은 [requirements/community.md](../requirements/community.md)(MVP-C01~C10)가 기준이다. 칼럼 이름과 인덱스는 구현할 때 확정한다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `post` | `id`, `member_id`(FK → member, NULL 허용), `title`, `content`, `etf_ticker`(NULL 허용), `created_at`, `updated_at`(NULL 허용), `deleted_at`(NULL 허용) | 제목 1~50자, 본문 1~2,000자. `etf_ticker`는 6자리 문자열(앞자리 0 보존)이고 ETF 기본 정보를 가리킨다. 탈퇴하면 `member_id`를 비운다(`ON DELETE SET NULL`). `updated_at`이 있으면 '(수정됨)'. 소프트 삭제는 `deleted_at`. 목록은 `deleted_at IS NULL`을 최신순으로 읽는다 |
| `comment` | `id`, `post_id`(FK → post), `member_id`(FK → member, NULL 허용), `content`, `created_at`, `updated_at`(NULL 허용), `deleted_at`(NULL 허용) | 본문 1~500자. 탈퇴하면 `member_id`를 비운다(`ON DELETE SET NULL`). 글이 소프트 삭제되면 딸린 댓글도 보이지 않는다(글의 `deleted_at`으로 판정). 댓글 수는 삭제되지 않은 댓글 수 |

- 제목·본문·댓글의 글자 수는 코드 포인트 단위다([커뮤니티 공통 규칙](../requirements/community.md#mvp-c03c04c07c08-공통-글자-수와-공백-처리)). utf8mb4 `VARCHAR`의 길이 단위와 같으므로 `title VARCHAR(50)`, 글 `content VARCHAR(2000)`, 댓글 `content VARCHAR(500)`으로 둘 수 있다.
- 작성자 캐릭터(MVP-C10)는 따로 저장하지 않고, 조회할 때 회원의 현재 투자 성향 결과에서 유형 코드를 읽는다.
- 게시글·댓글 등록은 요청 중 FE 등록 버튼을 비활성화한다(MVP-C03·C07). 응답 유실 후 재등록 시 중복 가능성을 허용한다.

## 추가 예정 테이블

수집 배치 설계에서 나온 목록이다.

시세 이력, 상위 10종목 스냅샷, 전체 구성종목, 보수, 보수 변경 이벤트, 분배금, 위험 수준, 수집 이력(`batch_run_log`), 실패 종목(`batch_failed_item`), 휴장일(`market_holiday`), ETF 기본 정보(상장폐지 상태 포함)

- ETF 임베딩(`etf_embedding`): 종목 식별자, 벡터, 입력 텍스트 해시, 모델, 생성 시각을 보관한다. 갱신 실패 시 마지막 성공 벡터와 해당 해시·모델·생성 시각을 유지한다([ADR 0024](../adr/0024-embedding-mysql-in-memory-gms.md)). 상세 스키마는 구현 시 정한다.
