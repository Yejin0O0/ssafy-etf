# ERD와 테이블 정의

> 원본: 노션 「시스템 설계 · ERD · API」 (2026-12-03 내보내기에서 이전)

> **작성 중.** 스키마의 원본은 Flyway 마이그레이션 파일(`backend/src/main/resources/db/migration/`)이 생기면 그쪽으로 옮긴다. 인증 테이블(1절)은 `V1__create_member_auth_tables.sql`(Issue #11), ETF 데이터 테이블(7절)과 `publish_state`(8절)는 `V5__create_etf_data_tables.sql`(Issue #28), ETF 소식 테이블(9절)은 `V18__create_update_tables.sql`(Issue #346)에 있다.

- 절마다 상태를 적는다. **확정**은 팀이 정했거나 마이그레이션이 있는 테이블이다. **초안**은 2026-12-07에 요구사항·설계 문서를 바탕으로 만든 안이고, [미결 목록](../../etf-docs-open-items.md#2-미결-목록) A16에서 묶음별로 확인한 뒤 확정으로 바꾼다.
- 칼럼 타입과 인덱스는 마이그레이션을 만들 때 확정한다. 이 문서는 키·유니크·FK·삭제 동작·보관 기간을 정한다.
- ETF를 가리키는 칼럼은 종목코드 문자열이다(6자리, 앞자리 0 보존, 용어집 `ticker`). ETF 데이터 테이블에서는 `ticker`, 다른 도메인 테이블에서는 `etf_ticker`로 쓴다.
- 시점 값은 UTC로 저장하고, 거래일 기준일은 한국 날짜 그대로 `DATE`로 저장한다([data-pipeline.md](data-pipeline.md) 시간대).

## 전체 관계도

```mermaid
erDiagram
    member ||--o| local_account : "이메일 회원"
    member ||--o{ social_account : "소셜 회원"
    member ||--o{ login_session : ""
    login_session ||--o{ refresh_token : ""
    member ||--o{ password_reset_token : ""
    member ||--o| risk_profile_result : "최신 1건"
    member |o--o{ risk_profile_guest_result : "이전한 회원"
    member |o--o{ risk_profile_response_log : "탈퇴 시 NULL"
    member ||--o{ interest_etf : ""
    member ||--o{ etf_rating : ""
    member |o--o{ post : "탈퇴 시 NULL"
    member |o--o{ comment : "탈퇴 시 NULL"
    member ||--o{ follow : "팔로우함"
    member ||--o{ follow : "팔로우받음"
    post ||--o{ comment : ""
    etf ||--o{ interest_etf : ""
    etf ||--o{ etf_rating : ""
    etf ||--o{ etf_rating_demo : ""
    etf |o--o{ post : "ETF 태그"
    etf ||--o{ etf_price_daily : "FK 없음"
    etf ||--o| etf_current_price : ""
    etf ||--o| etf_fee : ""
    etf ||--o{ etf_fee_change : ""
    etf ||--o{ etf_holding : ""
    etf ||--o{ etf_holding_top10_snapshot : "FK 없음"
    etf ||--o{ etf_distribution : ""
    etf ||--o| etf_risk_level : ""
    etf ||--o| etf_embedding : ""
    etf ||--o{ etf_info_change : ""
    etf |o--o{ update_item : "ETF 자체 변화"
    update_company |o--o{ update_item : "기업 공시"
    update_item |o--o{ update_item : "정정 대상"
    update_item ||--o| update_source_text : ""
    update_item ||--o| update_explanation : ""
```

`email_verification`, `login_failure`, `event_log`, `batch_run_log`, `batch_failed_item`, `market_holiday`, `publish_state`, `update_source_state`, `bok_rate_meeting`은 다른 테이블과 FK로 잇지 않는다.

## 1. 인증 (확정)

결정 내용과 근거는 [인증 및 보안 설계](auth.md) 를 따른다. 회원 규칙은 [requirements/auth.md](../requirements/auth.md)(MVP-A01~A06)가 기준이다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `member` | `id`, `nickname`, `role`(USER / ADMIN), `terms_version`, `terms_agreed_at`, `created_at`, `updated_at` | 로그인 수단과 무관한 회원 공통 정보. 닉네임 UNIQUE(영문 대소문자 무시, MVP-A01). `terms_version`·`terms_agreed_at`은 가입 때 동의한 약관 버전과 시각이다(이메일·카카오 공통, 필수). 이용약관과 개인정보 수집·이용을 한 묶음 버전으로 보고, 만 14세 이상은 확인만 하고 저장하지 않는다 |
| `local_account` | `member_id`(PK, FK → member), `email`, `password_hash`, `created_at` | `email` UNIQUE. 이메일 회원만 존재 |
| `social_account` | `id`, `member_id`(FK → member), `provider`(KAKAO), `provider_user_id`, `created_at` | UNIQUE(`provider`, `provider_user_id`). 소셜 회원만 존재. 카카오 이메일은 받지 않는다(MVP-A01) |
| `login_session` | `family_id`(PK), `member_id`(FK → member), `revoked_at`(NULL 허용), `created_at` | 로그인별 family 상태. 인증 요청 시 회원·활성 여부 확인. 종료 기록은 기발급 Access의 유효기간 동안 판정 가능해야 함. 하루 한 번 정리: 종료 후 30분이 지난 행과 남은 `refresh_token`이 없는 활성 행을 지운다([auth.md](auth.md) 03절) |
| `refresh_token` | `id`, `member_id`(FK → member), `family_id`(FK → login_session), `token_hash`, `used_at`(NULL 허용), `expires_at`, `created_at` | `token_hash` UNIQUE, `family_id` 인덱스 |

- 탈퇴는 완전 삭제이므로 회원을 참조하는 테이블(로그인 수단, 로그인 family·Refresh 토큰, 비밀번호 재설정 링크, 관심 ETF, ETF 평가, 투자 성향 결과)은 `ON DELETE CASCADE`
- 예외: 테스트 응답 로그(MVP-T10)는 사용자 ID만 지우고 익명 기록으로 남긴다(`ON DELETE SET NULL`). ETF 평가는 행을 지워 집계에서 뺀다(MVP-D08, 5절). 커뮤니티 게시글·댓글도 작성자 ID만 지우고 남긴다(`ON DELETE SET NULL`, 아래 커뮤니티 테이블)
- 마이그레이션에서 닉네임 중복은 `UNIQUE((LOWER(nickname)))` 함수 인덱스로, 정규화한 `email`과 카카오 회원번호는 대소문자를 구분하는 `utf8mb4_bin`으로 막는다. 시각 칼럼은 `DATETIME(6)`이고 앱의 시각으로 넣고 비교한다
- 나중에 계정을 연결할 때는 한 `member`에 `local_account`와 `social_account`를 함께 붙이면 되므로 테이블 구조는 바뀌지 않음

## 2. 인증 보조 (확정)

이메일 인증 코드(MVP-A01), 로그인 실패 횟수·잠금(MVP-A02), 비밀번호 재설정 링크(MVP-A04)다. 값은 [auth.md](auth.md) 정책 표를 따른다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `email_verification` | `email`(PK, 정규화한 값), `code_hash`, `previous_code_hash`(NULL 허용), `fail_count`, `sent_at`, `expires_at`, `verified_at`(NULL 허용), `proof_hash`(NULL 허용), `proof_expires_at`(NULL 허용), `proof_used_at`(NULL 허용) | 이메일마다 한 행. 다시 보내면 행을 덮어써 이전 코드가 바로 무효가 되고 `fail_count`도 0부터 센다. 바로 전 코드는 `previous_code_hash`에 남겨, 이전 메일의 코드를 넣으면 틀림(400)이 아니라 무효(410)로 답한다. 코드 10분, 재발송은 `sent_at`에서 1분 뒤부터, 5번 틀리면 무효. 맞으면 가입용 증표를 만든다(`proof_hash`, 30분). 가입이 성공한 트랜잭션에서 `proof_used_at`을 적고, 가입 요청의 이메일은 이 행의 `email`을 쓴다. 다시 보내면 증표 칼럼도 비워 이전 증표가 무효가 된다([auth.md](auth.md) 이메일 인증 증표) |
| `login_failure` | `email`(PK, 정규화한 값), `fail_count`, `locked_until`(NULL 허용), `last_failed_at` | 회원과 잇지 않는다(가입하지 않은 이메일도 같게 센다, 가입 여부를 드러내지 않음). 5번 연속 실패하면 `locked_until` = 지금 + 10분. 로그인에 성공하거나 비밀번호를 재설정하면 행을 지운다 |
| `password_reset_token` | `id`, `member_id`(FK → member), `token_hash`, `expires_at`, `used_at`(NULL 허용), `created_at` | `token_hash` UNIQUE. 30분 유효·1회용. 새 링크 메일 발송에 성공하면 그 회원의 이전 행을 지워 이전 링크를 무효로 만든다. 새 행은 메일 발송 전에 커밋하고, 발송이 실패하면 그 새 행만 지워 이전 미사용 링크와 원래 만료 시각을 유지한다. 재설정이 완료되면 그 회원의 아직 무효화되지 않은 모든 행에 `used_at`을 기록한다. 재요청 1분 간격은 `created_at`으로 본다. 이메일 계정이 없는 이메일은 행을 만들지 않는다. 탈퇴하면 함께 지운다(`ON DELETE CASCADE`) |

- 코드·증표·재설정 링크는 원문 대신 해시를 저장한다(`refresh_token`과 같다).
- 하루 한 번 정리한다. 만료된 지 하루가 지난 `email_verification`·`password_reset_token` 행과, 잠금이 풀리고 마지막 실패에서 하루가 지난 `login_failure` 행을 지운다.

## 3. 투자 성향 테스트 (확정)

규칙은 [requirements/risk-profile.md](../requirements/risk-profile.md)의 MVP-T04·T10~T12와 T12 보충(비회원 결과 저장 흐름)이 기준이다.

### 3-1. 결과

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `risk_profile_result` | `member_id`(PK, FK → member), `profile_type`, `investment_period`, `interest_topic`, `answers`, `question_version`, `completed_at`, `version` | 회원 결과. 회원당 최신 1건이고 다시 하면 덮어쓴다(MVP-T12). `version`은 덮어쓸 때마다 올린다. 결과 이전 요청에 담긴 '사용자가 확인한 계정 결과의 버전'과 비교해, 확인한 뒤 결과가 바뀌었으면 덮어쓰지 않는다(T12 보충 3). 탈퇴하면 함께 지운다(`ON DELETE CASCADE`) |
| `risk_profile_guest_result` | `result_id`(PK, UUID), `profile_type`, `investment_period`, `interest_topic`, `answers`, `question_version`, `completed_at`, `created_at`, `claimed_member_id`(FK → member, NULL 허용), `claimed_at`(NULL 허용) | 비회원 임시 결과와 결과 이전 기록. 서버가 채점한 값을 두고, 이전하면 `risk_profile_result`로 복사한 뒤 `claimed_member_id`·`claimed_at`을 같은 트랜잭션에서 적는다. 같은 회원이 같은 `result_id`로 다시 요청하면 이 기록으로 이미 저장된 결과를 돌려주고, 다른 회원의 요청은 거부한다. 이전한 회원이 탈퇴하면 함께 지운다(`ON DELETE CASCADE`) |

- 하루 한 번 정리한다. 이전하지 않은 행은 `created_at`에서 24시간이 지나면, 이전한 행은 `claimed_at`에서 24시간이 지나면 지운다. 이전하지 않은 행은 24시간이 지나면 정리 전이라도 만료로 보고 거부한다(T12 보충 5).
- 이전 기록을 따로 두지 않고 임시 결과 행에 적는다. 이전한 행을 24시간 더 두는 것은 응답 유실 뒤 재요청을 확인하기 위해서다.
- `answers`는 문항별 답(문항 ID → 선택지 ID)이다.

### 3-2. 응답 로그·이벤트 로그

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `risk_profile_response_log` | `id`, `attempt_id`, `member_id`(FK → member, NULL 허용), `result_id`(NULL 허용), `answers`, `profile_type`, `investment_period`, `interest_topic`, `risk_limit`, `question_version`, `entry_path`(홈/공유), `channel`(유입 채널), `created_at` | 완료한 시도마다 1건(MVP-T10). `attempt_id` UNIQUE로 같은 시도의 재전송은 새 행을 만들지 않고, 이 행에 저장한 첫 채점 값(유형·투자 기간·관심 분야·위험 한도)과 `result_id`(비회원 임시 결과의 ID, 회원이면 비움)를 그대로 돌려준다(MVP-T04 보충). 그사이 문항이 바뀌어도 다시 채점하지 않는다. `result_id`는 FK로 잇지 않는다(임시 결과는 24시간 뒤 지워진다). 비회원은 `member_id`가 비어 있다. 탈퇴하면 `member_id`만 비운다(`ON DELETE SET NULL`). 프로젝트 기간 동안 지우지 않는다 |
| `event_log` | `id`, `event_type`, `attempt_id`(NULL 허용), `entry_path`(NULL 허용), `ref`(`share`/`copy`, NULL 허용), `share_channel`(NULL 허용), `etf_ticker`(NULL 허용), `created_at` | 테스트 시작, 결과 도달, 공유 클릭, 공유 화면 조회, ETF 후보 클릭(MVP-T11). UNIQUE(`attempt_id`, `event_type`)로 시작·결과 도달을 시도마다 한 번만 남긴다. `attempt_id`는 시작·결과 도달에만 채운다. 공유 클릭·공유 화면 조회·ETF 후보 클릭은 한 시도에서 여러 번 생길 수 있어 비워 두고, 그래서 이 제약에 걸리지 않는다. 회원 ID를 두지 않는다(사람 단위로 묶지 않고 공유자를 추적하지 않음). 쓰기 한도를 넘은 요청은 행을 만들지 않는다. 하루 한 번 정리한다: `attempt_id`가 없는 행 중 `created_at`에서 90일이 지난 행을 지운다. 시작·결과 도달 행은 UNIQUE가 정리 뒤에도 재전송을 막도록 지우지 않는다(MVP-T11 보충) |

## 4. 관심 ETF (확정)

규칙은 [requirements/interest-etf.md](../requirements/interest-etf.md)(MVP-W01~W03)가 기준이다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `interest_etf` | `member_id`(FK → member), `etf_ticker`(FK → etf), `created_at` | PK(`member_id`, `etf_ticker`). 회원당 30개는 등록할 때 `member` 행을 잠그고 개수를 세서 확인한다(W01·W02 공통 동시성). 삭제는 행을 지우고, 다시 등록하면 새 `created_at`이다. 목록은 `created_at` 최신순. ETF가 상장폐지돼도 남긴다. 탈퇴하면 함께 지운다(`ON DELETE CASCADE`) |

## 5. ETF 평가 (확정)

규칙은 [requirements/etf-detail.md](../requirements/etf-detail.md)의 MVP-D08·D09가 기준이다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `etf_rating` | `member_id`(FK → member), `etf_ticker`(FK → etf), `rating`(`LIKE`/`DISLIKE`), `created_at`, `updated_at` | PK(`member_id`, `etf_ticker`)로 1인 1표. '평가 없음'은 행이 없는 상태다(취소하면 행을 지운다). 탈퇴하면 함께 지워 집계에서 빠진다(`ON DELETE CASCADE`). 상장폐지 ETF는 새 평가를 받지 않고 행은 지우지 않는다 |
| `etf_rating_demo` | `etf_ticker`(PK, FK → etf), `like_count`, `dislike_count` | 시연용 예시 평가를 ETF별 개수로 둔다. 실제 평가와 따로 두고, 집계할 때 실제 평가 수에 더해 N과 5명 기준에 넣는다. 이 테이블에 행이 있는 ETF는 '시연용 예시 평가 포함'을 표시한다(MVP-D09). 시드로 넣는다 |

## 6. 커뮤니티 (확정)

규칙은 [requirements/community.md](../requirements/community.md)(MVP-C01~C10, 팔로우는 MVP-C17~C20)가 기준이다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `post` | `id`, `member_id`(FK → member, NULL 허용), `title`, `content`, `etf_ticker`(NULL 허용), `created_at`, `updated_at`(NULL 허용), `deleted_at`(NULL 허용) | 제목 1~50자, 본문 1~2,000자. `etf_ticker`는 6자리 문자열(앞자리 0 보존)이고 ETF 기본 정보를 가리킨다. 탈퇴하면 `member_id`를 비운다(`ON DELETE SET NULL`). `updated_at`이 있으면 '(수정됨)'. 소프트 삭제는 `deleted_at`. 목록은 `deleted_at IS NULL`을 최신순으로 읽는다 |
| `follow` | `follower_id`(FK → member), `followee_id`(FK → member), `created_at` | PK(`follower_id`, `followee_id`)로 같은 팔로우를 한 번만 둔다. 인덱스(`followee_id`, `created_at`)로 팔로워 목록을 읽는다(팔로잉 목록은 PK 앞부분을 쓴다). 자기 자신 행은 서버가 거절한다. 언팔로우는 행을 지우고, 다시 팔로우하면 새 `created_at`이다. 두 FK 모두 탈퇴하면 함께 지운다(`ON DELETE CASCADE`) |
| `comment` | `id`, `post_id`(FK → post), `member_id`(FK → member, NULL 허용), `content`, `created_at`, `updated_at`(NULL 허용), `deleted_at`(NULL 허용) | 본문 1~500자. 탈퇴하면 `member_id`를 비운다(`ON DELETE SET NULL`). 글이 소프트 삭제되면 딸린 댓글도 보이지 않는다(글의 `deleted_at`으로 판정). 댓글 수는 삭제되지 않은 댓글 수 |

- 제목·본문·댓글의 글자 수는 코드 포인트 단위다([커뮤니티 공통 규칙](../requirements/community.md#mvp-c03c04c07c08-공통-글자-수와-공백-처리)). utf8mb4 `VARCHAR`의 길이 단위와 같으므로 `title VARCHAR(50)`, 글 `content VARCHAR(2000)`, 댓글 `content VARCHAR(500)`으로 둘 수 있다.
- 작성자 캐릭터(MVP-C10)는 따로 저장하지 않고, 조회할 때 회원의 현재 투자 성향 결과에서 유형 코드를 읽는다.
- 게시글·댓글 등록은 요청 중 FE 등록 버튼을 비활성화한다(MVP-C03·C07). 응답 유실 후 재등록 시 중복 가능성을 허용한다.
- 댓글 작성·수정·삭제는 같은 트랜잭션에서 글 행을 `SELECT ... FOR SHARE`로 읽어 `deleted_at`을 확인하고, 글 삭제는 글 행을 `SELECT ... FOR UPDATE`로 잠근다. 글이 삭제된 뒤 들어온 댓글 쓰기는 항상 거부되고, 삭제 직전에 저장된 댓글은 글과 함께 숨겨진다([MVP-C05~C09 공통](../requirements/community.md#mvp-c05c09-공통-삭제된-글의-댓글)).
- 댓글 수는 칼럼으로 두지 않고 조회할 때 센다(삭제되지 않은 글의 삭제되지 않은 댓글). `comment`에 (`post_id`, `deleted_at`) 인덱스를 둔다.
- 팔로워 수·팔로잉 수도 칼럼으로 두지 않고 `follow`에서 센다(MVP-C17). 수 제한이 없어 팔로우할 때 `member` 행을 잠그지 않는다. 같은 팔로우가 동시에 들어와도 PK로 한 행만 남고, 둘 다 성공으로 응답한다(MVP-C18).
- 커뮤니티 팔로잉 탭(MVP-C20)은 `follow`와 `post`를 조인해 지금 팔로우 중인 회원의 `deleted_at IS NULL`인 글을 최신순으로 읽는다. 탈퇴한 회원은 `follow` 행이 없어 자연히 빠진다.

## 7. ETF 데이터 (확정)

스키마 원본은 [V5__create_etf_data_tables.sql](../../backend/src/main/resources/db/migration/V5__create_etf_data_tables.sql)이다. 칼럼 타입·단위·인덱스는 그 파일이 기준이고, 이 절은 키·FK·저장 방식을 요약한다.

수집·공개 규칙은 [data-pipeline.md](data-pipeline.md), 필드 출처는 [field-mapping.md](../data/field-mapping.md), 분류 칼럼은 [classification.md](../data/classification.md), 위험 수준은 [risk-level.md](risk-level.md)가 기준이다. 원본의 키 없음·`null`·빈 문자열은 `null`로 저장한다([공통 결측 규칙](../data/field-mapping.md#공통-결측-규칙)).

| 테이블 | 칼럼 | 제약·저장 방식 |
| --- | --- | --- |
| `etf` | `ticker`(PK), `name`(KRX `ISU_NM`), `isin`, `issuer`, `listed_date`, `index_name_krx`, `index_name_etfro`, `asset_class`, `region`, `themes`(JSON), `is_market_representative`, `is_short_term_cash`, `currency_hedged`, `yield_multiple`, `asset_path`, `market_path`, `theme_code`, `distribution_frequency`, `distribution_rate`, `return_1m`, `return_3m`, `return_1y`, `return_2y`, `etfro_as_of`, `etfro_last_success_date`, `holdings_as_of`, `holdings_count`, `holdings_disclosure_policy`, `listing_status`(LISTED/DELISTED), `missing_since`, `delisted_detected_on`, `delisted_on`, `created_at`, `updated_at` | ETF 기본 정보. KRX 목록에 새로 나오면 추가하고 지우지 않는다. 분류 칼럼과 계산에 쓴 ETFro 원본(`asset_path`·`market_path`·`theme_code`)을 함께 둔다. 구성 공개 범위(`holdings_count`·`holdings_disclosure_policy`)와 최근 12개월 분배율(`distribution_rate`, 퍼센트)은 ETFro 원본 값이고 NULL은 미확인이다(MVP-D03·D06). 상장폐지는 상태·감지일·폐지일만 바꾸고, `missing_since`는 2거래일 유예용이다 |
| `etf_price_daily` | `ticker`, `base_date`, `close_price`, `change_price`, `change_rate`, `open_price`, `high_price`, `low_price`, `volume`, `trade_value`, `market_cap`, `net_assets`, `nav`, `listed_shares`, `collected_at` | PK(`ticker`, `base_date`). 기준일별로 쌓는다. 검증에서 제외한 종목의 행은 만들지 않는다(가짜 행 없음). 위험 수준은 이 행만 쓴다 |
| `etf_current_price` | `ticker`(PK), `price_base_date`, `close_price`, `change_rate`, `trade_value`, `net_assets`, `is_stale` | 공개할 때 종목별 가장 최근 실제 시세 행으로 다시 만든다. 그 행의 기준일이 공개 기준일보다 오래되면 '종가 미갱신'(`is_stale`)이고 `change_rate`·`trade_value`는 `null`이다. 목록 정렬과 표시가 이 테이블을 읽는다 |
| `etf_fee` | `ticker`(PK), `total_fee`, `ter`, `trading_cost`, `components`(JSON, 세부 보수 항목), `as_of` | 덮어쓰기 |
| `etf_fee_change` | `id`, `ticker`, `base_date`, `before_value`(JSON), `after_value`(JSON), `created_at` | 보수가 바뀐 날 한 행. 지우지 않는다. 공개 테이블에 보수가 없던 종목(첫 공개 포함)은 `before_value`가 `NULL`이다. 실제로 바뀐 보수만 읽으려면 `before_value IS NOT NULL`로 거른다 |
| `etf_holding` | `ticker`, `holding_rank`, `name`, `name_ko`, `symbol`, `code`, `market`, `weight`, `evaluation_amount`, `unit_per_cu`, `is_cash_or_derivative` | PK(`ticker`, `holding_rank`). 전체 구성종목. 종목마다 통째로 덮어쓰고 구성 기준일은 `etf.holdings_as_of`에 둔다. 현금·파생 행은 `code`가 비어 있을 수 있어 순위를 키로 쓴다. 순위 칼럼은 MySQL 예약어 `rank`를 피해 `holding_rank`다 |
| `etf_holding_top10_snapshot` | `ticker`, `base_date`, `holding_rank`, `name`, `code`, `weight` | PK(`ticker`, `base_date`, `holding_rank`). 상위 10종목을 기준일별로 쌓는다(비중 추이·편입·편출 감지용). 가장 큰 테이블이다(하루 약 1.2만 행) |
| `etf_distribution` | `ticker`, `record_date`(지급기준일), `pay_date`, `amount_per_share`, `updated_at` | PK(`ticker`, `record_date`) upsert. 금액·실지급일이 바뀌면 덮어쓰고 로그에 남긴다. ETFro 최근 목록에서 빠진 과거 건은 지우지 않는다 |
| `etf_risk_level` | `ticker`(PK), `risk_level`(1~6, NULL 허용), `volatility`, `calc_base_date`, `method`(표준/대체 기준), `weeks_used`, `calc_period_start`·`calc_period_end`(NULL 허용), `missing_reason`(NULL 허용) | 수집이 끝난 뒤 계산해 덮어쓴다. 계산할 수 없으면 `risk_level`이 `null`이고 사유를 둔다([risk-level.md](risk-level.md)). `calc_period_start`·`calc_period_end`는 σ 계산에 실제 쓴 가장 오래된·가장 최근 주간 종가의 날짜이고, 자산 분류 대체 기준과 계산하지 못한 경우는 비어 있다(risk-level.md 1-4, V15). 계산 작업이 실패하면 이전 값을 유지한다 |
| `etf_embedding` | `ticker`(PK), `vector`(BLOB), `input_text`, `text_hash`, `model`, `created_at` | [ADR 0024](../adr/0024-embedding-mysql-in-memory-gms.md). 갱신에 실패하면 마지막 성공 벡터와 그때의 해시·모델·생성 시각을 유지한다. 상장폐지 뒤 재생성할 수 있게 `input_text`를 보존한다. 실패·생성 불가는 `batch_failed_item`에 남긴다 |

- `etf`를 뺀 공개 테이블은 `ticker`로 `etf`를 가리킨다(FK, 삭제 동작 없음. `etf` 행은 지우지 않는다). 기준일별로 쌓는 `etf_price_daily`·`etf_holding_top10_snapshot`은 예외로 FK를 두지 않는다. 공개 전 신규 상장 종목의 행을 써야 하기 때문이다([ADR 0030](../adr/0030-published-data-split-hybrid.md) 2026-12-12 개정). V5에서 만든 FK를 `V14__drop_etf_fk_on_daily_tables.sql`에서 없앴다.
- 분류·상태 칼럼에 넣는 코드 값은 아래와 같다. `null`은 미확인이다. 코드의 enum 이름도 같게 둔다.

  | 칼럼 | 코드 값 |
  | --- | --- |
  | `asset_class` | `STOCK`(주식) · `BOND`(채권) · `COMMODITY`(원자재) · `REAL_ESTATE`(부동산) · `CURRENCY`(통화) · `MIXED`(혼합) · `OTHER`(기타) |
  | `region` | `DOMESTIC`(국내) · `US`(미국) · `OTHER_OVERSEAS`(기타 해외) |
  | `themes` | 테마 이름 그대로의 JSON 배열(예: `["반도체", "AI·기술"]`). 관심 분야와 글자까지 같아야 해서 코드로 바꾸지 않는다 |
  | `distribution_frequency` | `MONTHLY`(월) · `QUARTERLY`(분기) · `SEMI_ANNUAL`(반기) · `ANNUAL`(연) · `NONE`(없음) · `UNDETERMINED`(판단 불가). `null`은 정보 미확인 |
  | `etf_risk_level.method` | `STANDARD`(156개) · `SHORT_HISTORY`(52~155개, 대체 기준) · `ASSET_CLASS`(52개 미만, 자산 분류 대체 기준) |
  | `etf_risk_level.missing_reason` | 결측 사유 코드(`CHECKING` 등, GLOSSARY). 미확인은 `null` |

- 금액은 KRX 값(정수 원)이 `BIGINT`, ETFro 값이 `DECIMAL(20,2)`다. 비율은 원본 퍼센트 값 그대로 `DECIMAL(10,6)`에 두고, BE가 API 응답을 만들 때 한 번만 소수로 바꾼다(÷100). 위험 수준의 `volatility`만 소수 비율이다. 칼럼별 단위는 마이그레이션 주석에 있다.
- 공개본은 [ADR 0030](../adr/0030-published-data-split-hybrid.md)대로 나눈다.
  - 기준일별로 쌓는 `etf_price_daily`·`etf_holding_top10_snapshot`은 준비 테이블 없이 조회할 때 `base_date <= publish_state.published_base_date`로 거른다.
  - 덮어쓰거나 upsert하는 `etf`·`etf_current_price`·`etf_fee`·`etf_holding`·`etf_distribution`·`etf_risk_level`은 같은 구조의 준비 테이블(`etf_staging`, `etf_current_price_staging`, `etf_fee_staging`, `etf_holding_staging`, `etf_distribution_staging`, `etf_risk_level_staging`)을 둔다. 준비 테이블은 `CREATE TABLE ... LIKE`로 만들어 칼럼·키·인덱스·CHECK가 공개 테이블과 같고, FK는 두지 않는다(새 종목이 아직 `etf`에 없다).
  - 공개는 한 트랜잭션에서 준비 테이블을 공개 테이블로 옮기고 `etf_fee_change`와 `publish_state`를 함께 적는다. 공개 테이블에서 행을 지우지 않는다(`etf_holding`만 종목별로 통째로 바꾼다).
  - `etf_embedding`은 공개와 따로 돈다. 준비 테이블이 없다.

## 8. 배치 운영 (확정)

규칙은 [data-pipeline.md](data-pipeline.md)의 수집 이력·휴장일·저장 방식이 기준이다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `batch_run_log` | `id`, `job_name`, `base_date`, `status`, `total_count`, `success_count`, `fail_count`, `unidentified_count`, `error_type`, `error_message`, `retry_count`, `started_at`, `heartbeat_at`, `finished_at` | UNIQUE(`job_name`, `base_date`). 재실행하면 같은 행을 갱신한다. `INITIAL_LOAD`는 `base_date`에 적재 시작일을 넣는다. `unidentified_count`는 KRX 수집이 종목코드를 알 수 없어 제외한 행 수다. `KRX_DAILY`·`KRX_BACKFILL`만 채우고 위험 수준의 관측 가능 판정에 쓴다(risk-level.md 1-1). **확정**: `V12__create_batch_tables.sql`, 칼럼 추가는 `V15`에 있다 |
| `batch_failed_item` | `job_name`, `base_date`, `ticker`, `error_type`, `error_message`, `created_at` | PK(`job_name`, `base_date`, `ticker`). 다시 받아 성공하면 행을 지운다. ④ 검증 제외와 임베딩 '생성 불가'는 확인용으로 남긴다. **확정**: `V12__create_batch_tables.sql`에 있다 |
| `market_holiday` | `holiday_date`(PK), `name` | KRX 휴장일 시드. 초기 적재 시작일부터 시연 기간까지. **확정**: `V12__create_batch_tables.sql`에 있다(시드는 따로 넣는다) |
| `publish_state` | `id`(한 행), `published_base_date`, `published_at` | 공개 기준일. `id = 1` 한 행만 둔다(CHECK). 전체 공개가 성공하면 공개 트랜잭션 안에서 upsert한다([ADR 0030](../adr/0030-published-data-split-hybrid.md)). **확정**: `V5__create_etf_data_tables.sql`에 있다 |

## 9. ETF 소식 (확정)

규칙은 [requirements/updates.md](../requirements/updates.md)(UPD-01~07), 해설 방식은 [ADR 0038](../adr/0038-update-explanation-batch-llm.md), 수집 작업은 [data-pipeline.md](data-pipeline.md#etf-소식-수집)가 기준이다. 이 절의 테이블은 모두 `V18__create_update_tables.sql`([Issue #346](https://github.com/Yejin0O0/ssafy-etf/issues/346))에서 만든다. 칼럼 타입과 인덱스는 그 파일이 원본이다. 이 기능의 다른 이슈는 같은 테이블용 마이그레이션 버전을 따로 만들지 않는다.

| 테이블 | 칼럼 | 제약 |
| --- | --- | --- |
| `update_company` | `id`, `market`(`KR`/`US`), `company_key`(국내 본주 종목코드 6자리, 미국 정규화 티커), `corp_code`(DART 고유번호, NULL 허용), `cik`(SEC, NULL 허용), `name`, `is_target`, `needs_backfill`, `synced_at` | UNIQUE(`market`, `company_key`). 기업 연결표. `UPDATE_COMPANY_SYNC`가 upsert한다. `is_target`은 공개된 구성종목으로 판정한 5% 이상 대상 여부다(UPD-07 보충 '대상 기업'). `needs_backfill`은 새로 대상이 되어 최근 7일 공시를 거슬러 받아야 하는 기업이다([data-pipeline.md](data-pipeline.md#수집-범위와-이어-받기)). 대상에서 빠져도 행을 지우지 않고 `is_target`만 끈다. 우선주는 행을 따로 두지 않고 본주 행으로 잇는다. 미국 티커는 `.`을 `-`로 바꿔 둔다 |
| `update_item` | `id`, `source`(`DART`/`SEC`/`ETF`/`BOK`), `source_key`, `update_type`, `title`, `published_date`, `published_at`(NULL 허용), `source_url`, `target_kind`(`COMPANY`/`ETF`/`MARKET`), `company_id`(FK → update_company, NULL 허용), `etf_ticker`(FK → etf, NULL 허용), `corrects_item_id`(FK → update_item, NULL 허용), `is_correction`, `payload`(JSON, NULL 허용), `status`, `attempt_count`, `last_error`(NULL 허용), `created_at`, `updated_at` | UNIQUE(`source`, `source_key`)로 다시 수집해도 행이 늘지 않는다. 소식 원본이고 지우지 않는다. 키와 값은 아래 표를 따른다 |
| `update_source_text` | `update_item_id`(PK, FK → update_item), `text`, `text_hash`, `created_at` | 원문 발췌. 고치거나 요약하지 않은 원문 그대로다. `text_hash`로 같은 발췌인지 본다. 발표일에서 90일이 지나면 지운다 |
| `update_explanation` | `update_item_id`(PK, FK → update_item), `content`(JSON), `generator`(`LLM`/`TEMPLATE`), `model`(NULL 허용), `prompt_version`(NULL 허용), `check_result`(JSON, NULL 허용), `created_at` | 소식 해설. `content`는 [해설 스키마](updates-content.md#5-해설-json-스키마)를 따른다. LLM 해설만 `model`·`prompt_version`·`check_result`를 채운다. 다시 만들면 덮어쓴다. 발표일에서 90일이 지나면 지운다 |
| `etf_info_change` | `id`, `ticker`(FK → etf), `base_date`, `field`(`INDEX_NAME`/`NAME`), `before_value`, `after_value`, `created_at` | ETF 기본 정보 변경 이력. `etf_fee_change`와 같은 방식이다. 공개 트랜잭션에서 `index_name_krx` 또는 `name`이 공백 정리 뒤에도 바뀐 종목만 목표 거래일로 한 행 남긴다. 처음 공개되는 종목과 이전 값이 NULL인 경우는 남기지 않는다. 지우지 않는다 |
| `update_source_state` | `source`(PK: `DART`/`SEC`/`BOK`/`ETF`), `last_success_at`, `last_success_date` | 출처별 마지막 성공 수집 시각과 그때 받은 마지막 날짜. 성공한 실행만 갱신한다(실패는 `batch_run_log`에만 남긴다). 이어 받기의 시작 날짜와 화면의 기준 시각(UPD-01: 출처별 `last_success_at` 중 가장 오래된 시각)에 쓴다. `ETF`는 공개(`DAILY_PUBLISH`) 성공 시각이다 |
| `bok_rate_meeting` | `meeting_date`(PK), `statement_url`(NULL 허용) | 금통위 통화정책방향 결정회의 일정. 사람이 해마다 시드로 넣는다. `statement_url`은 그 결정의 한국은행 보도자료 링크이고, 나중에 사람이 채운다. 시드 파일은 `backend/src/main/resources/updates/bok-rate-meeting.csv`이고 서버를 켤 때 넣는다(#350, [data-pipeline.md](data-pipeline.md#수집-범위와-이어-받기)) |

`update_item`의 값:

| 칼럼 | 값 |
| --- | --- |
| `source_key` | DART 접수번호(`rcept_no`), SEC 접수번호(accession number), ETF 변화는 `{유형}:{종목코드}:{기준일}`(분배금은 지급기준일), 기준금리는 결정일 |
| `update_type` | DART `EARNINGS`(영업(잠정)실적), `RIGHTS_OFFERING`(유상증자 결정), `MERGER_SPLIT`(합병·분할 결정), `TRADING_HALT`(매매거래정지·상장폐지). SEC `SEC_EARNINGS`(2.02), `SEC_ACQUISITION`(2.01), `SEC_BANKRUPTCY`(1.03). ETF `FEE_CHANGE`, `INDEX_CHANGE`, `NAME_CHANGE`, `DISTRIBUTION`, `LISTING`, `DELISTING`. 기준금리 `BASE_RATE` |
| `published_date` | 한국 날짜(DATE). 7일 판정과 정렬에 쓴다(UPD-07 보충 '발표일') |
| `published_at` | SEC 접수 시각만 채운다. 다른 시점 값처럼 UTC로 저장하고 API가 한국 시각 오프셋을 붙인다. DART는 시각이 없어 비운다 |
| `target_kind` | 기업 공시는 `COMPANY`(`company_id` 채움), ETF 자체 변화는 `ETF`(`etf_ticker` 채움), 기준금리는 `MARKET` |
| `corrects_item_id` | DART 정정 공시가 잇는 원 공시(UPD-07 보충 '받는 유형'). 원 공시에서 최신 정정본은 이 칼럼을 거꾸로 따라가 찾는다. 잇지 못한 정정은 비우고 `is_correction`만 참이다 |
| `payload` | 템플릿 값(이전·이후 값, 금리, 금액, 날짜). 기업 공시는 비운다 |
| `status` | `COLLECTED`(해설 대기), `EXPLAINED`(해설 저장), `FALLBACK`(해설 실패·기본 문구), `HIDDEN`(운영자가 숨김, 또는 상장폐지를 되돌린 ETF의 상장폐지 소식), `SKIPPED`(수집했을 때 이미 7일이 지나 해설하지 않음). 화면과 API는 `EXPLAINED`·`FALLBACK`만 읽는다 |
| `attempt_count`, `last_error` | 해설 시도 횟수와 마지막 실패 사유(검사 이름 또는 오류 종류). 원문·해설 내용은 넣지 않는다 |

- 해설 실패는 `batch_failed_item`에 남기지 않는다. 그 테이블의 키가 `ticker`라 소식을 가리킬 수 없다. 대신 `attempt_count`·`last_error`로 남긴다.
- ETF 자체 변화와 기준금리 소식은 해설을 템플릿으로 함께 만들어 처음부터 `EXPLAINED`다. ETF 자체 변화 소식과 `etf_info_change`는 공개 트랜잭션에서 쓰므로 공개가 롤백되면 남지 않는다([ADR 0030](../adr/0030-published-data-split-hybrid.md)). 준비 테이블은 두지 않는다.
- 보관 정리: 하루 한 번 발표일에서 90일이 지난 `update_source_text`·`update_explanation` 행을 지운다. `update_item`은 남긴다(UPD-07).
- 비중과 담은 ETF 수는 저장하지 않고, 요청 때 공개된 `etf_holding`으로 계산한다(UPD-03·UPD-04).
