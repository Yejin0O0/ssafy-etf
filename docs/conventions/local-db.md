# 로컬 DB 구축

> BE를 로컬에서 실행하려면 MySQL에 아래 DB와 계정이 있어야 한다. 설정 원본은 `backend/src/main/resources/application-local.yml`과 `backend/.env.example`이다. 시크릿 관리 규칙은 [BE 컨벤션](backend.md) 9절을 따른다.

## 1. 팀 공통 값

모든 팀원이 같은 이름을 쓴다. 이름이 같아야 `application-local.yml`을 고치지 않고 실행된다.

| 항목 | 값 |
| --- | --- |
| MySQL 버전 | 8.4 |
| 주소 | `localhost:3306` |
| 데이터베이스 | `etf` (문자셋 `utf8mb4`, 정렬 `utf8mb4_0900_ai_ci`) |
| 계정 | `etf` |
| 비밀번호 | 각자 정한다. `backend/.env`에만 적고 커밋하지 않는다 |
| 권한 | `etf` 데이터베이스 전체. Flyway가 테이블을 만들고 바꾸므로 DDL 권한이 필요하다 |

- 테이블은 직접 만들지 않는다(Workbench에서도 만들지 않는다). BE를 실행하면 Flyway가 `backend/src/main/resources/db/migration/`의 마이그레이션을 적용한다.
- 운영(`prod`)은 이 값을 쓰지 않는다. 배포 환경의 환경변수로 주입한다.

## 2. MySQL 준비

둘 중 하나만 쓴다. 둘 다 3306 포트를 쓰므로 동시에 켜지 않는다.

### A. MySQL을 직접 설치한 경우 (MySQL Workbench)

MySQL 8.4 서버와 MySQL Workbench가 설치돼 있고, 서비스가 실행 중이어야 한다(Windows: 서비스 `MySQL84`, macOS: `brew services start mysql@8.4`).

Workbench는 버전마다 메뉴 구성이 다르다. 그래서 메뉴를 찾아 누르지 않고, 어느 버전에나 있는 SQL 편집기에서 SQL을 실행한다.

1. Workbench에서 root 계정 연결을 연다. 연결이 없으면 새 연결을 만들어 Host `localhost`, Port `3306`, User `root`로 접속한다. 서버 버전 경고가 나오면 계속 진행한다.
2. 연결이 열리면 가운데 SQL 편집기(`Untitled-1.sql` 같은 탭)에 아래를 붙여 넣는다. `비밀번호`는 직접 정한 값으로 바꾼다.

    ```sql
    CREATE DATABASE IF NOT EXISTS etf CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
    CREATE USER IF NOT EXISTS 'etf'@'localhost' IDENTIFIED BY '비밀번호';
    GRANT ALL PRIVILEGES ON etf.* TO 'etf'@'localhost';
    ```

3. 위쪽의 `Run`(번개 아이콘) 버튼으로 전체를 실행한다. 아래 `Output`에 세 줄 모두 성공으로 나오면 된다.
4. 왼쪽 `SCHEMAS` 목록에 `etf`가 보이는지 확인한다. 안 보이면 목록의 새로고침 아이콘을 누른다.
5. SQL 편집기 탭은 저장하지 않고 닫는다. 비밀번호가 파일에 남는다.

### B. Docker를 쓰는 경우

1. 먼저 4절 `.env`를 작성한다. compose가 `.env`의 `DB_USERNAME`, `DB_PASSWORD`로 계정을 만든다.
2. `backend/`에서 실행한다.

    ```powershell
    docker compose up -d
    ```

- `etf` 데이터베이스와 계정이 함께 만들어지고, 데이터는 `mysql-data` 볼륨에 남는다.
- root 비밀번호는 무작위로 만들어진다. root가 필요한 작업은 하지 않는다.
- `.env`의 계정을 나중에 바꾸면 기존 볼륨에는 반영되지 않는다. 6절의 초기화를 한다.

## 3. 접속 확인

Workbench에서 `etf` 계정으로 연결을 하나 더 만든다. 이후 DB를 볼 때도 root가 아니라 이 연결을 쓴다.

1. 새 연결을 만든다. Host `localhost`(BE 접속 주소와 같게), Port `3306`, User `etf`, 기본 스키마는 `etf`.
2. 비밀번호를 넣고 연결한다. 연결되고 `SCHEMAS`에 `etf`가 보이면 계정과 권한이 맞다.

Docker를 쓰는 경우도 같은 방법으로 확인한다.

## 4. `.env` 작성

`backend/.env.example`을 `backend/.env`로 복사하고 비밀번호를 채운다.

```text
DB_USERNAME=etf
DB_PASSWORD=2절에서 정한 비밀번호
JWT_SECRET=32자 이상 무작위 값
```

- `JWT_SECRET`은 Access 토큰 서명 키다([인증 설계](../design/auth.md) 06). 각자 만든다(예: `openssl rand -base64 48`). 없거나 32바이트보다 짧으면 BE가 시작하지 않는다.

- `.env`는 `.gitignore`에 있어 커밋되지 않는다. 다른 사람에게 보내지 않는다.
- BE는 `backend/`를 작업 폴더로 실행해야 `.env`를 읽는다. IDE 실행 설정의 작업 폴더도 `backend/`로 둔다.

## 5. BE 실행으로 확인

```powershell
.\mvnw.cmd spring-boot:run
```

- macOS·Linux는 `./mvnw spring-boot:run`.
- 로그에 `Database: jdbc:mysql://localhost:3306/etf ... (MySQL 8.4)`와 `Started EtfApplication`이 나오면 된다. 처음 실행하면 Flyway가 `flyway_schema_history` 테이블을 만든다.
- 마이그레이션·Mapper가 아직 없으면 `No migrations found`, `No MyBatis mapper was found` 경고가 나온다. 첫 기능이 들어오면 사라지는 경고라 무시한다.
- 다른 터미널에서 `http://localhost:8080/api/v1/health`가 `{"status":"UP"}`를 주는지 본다.

## 6. ETF 데이터 채우기

화면에 ETF가 나오려면 KRX 시세 3년치를 먼저 적재해야 한다([데이터 수집 배치](../design/data-pipeline.md) 초기 적재). 수집 기능이 들어온 뒤에 한다.

- KRX 인증키는 각자 발급해 `backend/.env`의 `KRX_AUTH_KEY`에만 둔다(`.env.example` 참고). 키를 채팅·커밋·로그에 붙이지 않는다.
- 휴장일 CSV를 먼저 넣는다(아래 '휴장일 넣기'). 적재 범위에 휴장일이 하나도 없으면 적재를 시작하지 않는다.
- 같은 DB를 쓰는 BE 서버와 다른 적재 명령을 모두 끈다. 공통 실행 잠금은 프로세스 하나 안에서만 막고, 새로 켜는 프로세스는 시작할 때 남아 있는 `RUNNING` 이력을 모두 `FAILED`로 바꾸기 때문이다. 적재가 끝난 뒤 서버를 다시 켠다.
- `backend/`에서 적재 명령으로 실행한다. 웹 서버 없이 적재만 하고 끝난다. KRX를 약 760번 호출한다.

    ```bash
    ./mvnw spring-boot:run -Dspring-boot.run.arguments=--batch.initial-load=true
    ```

    Windows PowerShell은 `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--batch.initial-load=true"`이다.
- 로그 마지막의 `초기 적재 결과: status=SUCCESS`를 확인한다. `FAILED`면 `SELECT base_date, status, error_type, error_message FROM batch_run_log WHERE job_name = 'KRX_BACKFILL' AND status = 'FAILED' ORDER BY base_date;`로 실패한 날을 보고, 원인(키, 휴장일 누락 등)을 고친 뒤 같은 명령을 다시 돌린다. 성공한 날은 건너뛴다.
- 초기 적재 뒤 첫 일상 수집(ADMIN 수동 API 또는 `ETF_BATCH_ENABLED=true` 자동 실행)은 거래일 08:30~16:00에 돌린다. 초기 적재를 이 시간대에 마쳤으면 그날 바로 수동으로 돌린다. 다음 거래일로 미루면 목표 거래일이 바뀌어 그날의 ETFro 스냅샷은 소급 수집하지 않는다. 시간대가 지났으면 다음 거래일에 돌린다. 저녁에 돌리면 ETFro가 이미 다음 날 스냅샷이라 공개까지 가지 않는다([데이터 수집 배치](../design/data-pipeline.md#실행-방식과-일상-수집)).
- ADMIN 수동 API(7절)로 초기 적재를 돌리는 기능은 아직 없다(etf-data/09 예정). 지금은 위 명령만 쓴다.
- 적재한 데이터는 Git에 올리지 않는다. DB 덤프를 주고받지 않고 각자 적재한다([ADR 0029](../adr/0029-no-db-dump-restore.md)).

### 휴장일 넣기

거래일 계산(목표 거래일, 기대 기준일, 카드 만료 판단)은 `market_holiday`의 휴장일을 쓴다([데이터 수집 배치](../design/data-pipeline.md#휴장일)). 초기 적재 전에 넣는다.

1. KRX [휴장일 페이지](https://open.krx.co.kr/contents/MKD/01/0110/01100305/MKD01100305.jsp)에서 초기 적재 시작일(T₀ − 1,106일)부터 시연 기간까지의 휴장일을 받는다. '한국거래소'를 고르고 연도마다 조회한다. 표는 `일자`(`yyyy-MM-dd`)·`요일`·`비고`(휴일명) 세 칸이고 평일 휴장일만 나온다. 연말 휴장과 임시 휴장도 들어 있다. 토·일요일은 넣지 않아도 된다.
    - 연도 목록은 2016년부터 올해까지다. 시연이 다음 해로 넘어가는데 다음 해가 목록에 없으면 KRX 공지를 보고 더한다.
    - 2026-12-14 실측: 초기 적재 범위의 평일 휴장일이 모두 이 표에 있었고, 그날들은 KRX 일별 시세에서 종가가 모두 빈 날과 같았다(미결 C13).
2. `backend/market-holiday.csv`를 UTF-8로 만들고 한 줄에 하나씩 `날짜,이름`으로 적는다. 표의 `일자`를 날짜에, `비고`를 이름에 그대로 옮긴다. 날짜는 `yyyy-MM-dd`이고 이름은 비워도 된다. 첫 줄 머리글 `holiday_date,name`, 빈 줄, `#`로 시작하는 줄은 건너뛴다.

    ```text
    holiday_date,name
    2099-01-01,예시 휴장일
    ```

3. BE를 켜면 이 파일을 `market_holiday`에 넣는다. 이미 있는 날짜는 이름만 바뀌어 다시 켜도 겹치지 않는다. 로그에 `휴장일 CSV를 넣었습니다`가 나오면 된다. 형식이 틀린 줄이 있으면 줄 번호를 알리고 BE가 뜨지 않는다.

- 파일은 `.gitignore`에 있어 커밋되지 않는다. KRX에서 받은 자료이고 레포가 공개 저장소라 Git에 올리지 않는다([데이터 출처](../data/sources.md) 이용 범위). 다른 노트북에는 각자 만든다.
- 파일이 없으면 경고(`휴장일 CSV가 없어`)만 남기고 이미 넣은 휴장일로 계산한다. 휴장일이 하나도 없으면 토·일요일만 빼고 센다.
- 파일에서 날짜를 지워도 `market_holiday`의 행은 지워지지 않는다. 잘못 넣은 날짜는 `DELETE FROM market_holiday WHERE holiday_date = '날짜';`로 지운다.
- 다른 위치의 파일을 쓰려면 `backend/.env`나 환경변수의 `MARKET_HOLIDAY_SEED_FILE`에 경로를 준다. `.env`는 properties 형식으로 읽혀 역슬래시(`\`)가 사라지므로 Windows 경로도 슬래시로 쓴다(예: `C:/data/market-holiday.csv`). 경로가 틀리면 파일이 없는 것과 같이 경고만 남으므로, 켠 뒤 로그에 `휴장일 CSV를 넣었습니다`가 나오는지 확인한다.
- 시연 전에 임시 휴장이 생겼는지 다시 확인하고 파일에 더한다.

## 7. 담당자 계정을 ADMIN으로 바꾸기

수동 배치 API(`/api/v1/admin/batch/...`)는 ADMIN 역할만 부를 수 있다([데이터 수집 배치](../design/data-pipeline.md) 실행 방식). ADMIN 가입 화면은 없으므로, 담당자가 일반 가입을 한 뒤 SQL로 역할을 바꾼다.

```sql
UPDATE member SET role = 'ADMIN' WHERE nickname = '담당자 닉네임';
```

- 바꾼 뒤 다시 로그인해야 새 역할이 토큰에 반영된다.
- 로컬 DB에서만 한다. 시연 서버 계정은 담당자가 같은 SQL로 직접 바꾸고, 계정 정보는 Git에 남기지 않는다.

## 8. 초기화

마이그레이션을 처음부터 다시 적용하고 싶을 때 쓴다. 데이터가 모두 지워진다.

- 직접 설치: Workbench root 연결의 SQL 편집기에서 `DROP DATABASE etf;`를 실행한 뒤, 2절 A의 SQL 중 첫 줄(`CREATE DATABASE`)만 다시 실행한다. 계정과 권한은 남아 있다.
- Docker: `docker compose down -v`로 볼륨까지 지운 뒤 `docker compose up -d`.
- 더미 DB 초기화는 10절을 따른다. `etf` 초기화와 서로 영향을 주지 않는다.

## 9. 자주 나는 오류

| 오류 | 원인과 해결 |
| --- | --- |
| `Could not resolve placeholder 'DB_USERNAME'` | `backend/.env`가 없거나, 작업 폴더가 `backend/`가 아니다 |
| `Access denied for user 'etf'@'localhost'` | 비밀번호가 `.env`와 다르거나 계정이 없다. 3절로 확인한다 |
| `Unknown database 'etf'` | 2절 A의 `CREATE DATABASE`를 실행하지 않았다 |
| `Communications link failure` | MySQL이 꺼져 있거나 3306이 아닌 포트에서 실행 중이다 |
| `Public Key Retrieval is not allowed` | MySQL이 SSL 없이 실행 중일 때 난다. 접속 주소를 각자 바꾸지 말고 팀에 알려 `application-local.yml`을 함께 고친다 |
| Docker 실행 시 `port is already allocated` | 직접 설치한 MySQL이 3306을 쓰고 있다. 하나만 켠다 |
| dummy 프로필에서 `Communications link failure` | 더미 DB가 꺼져 있다. Docker는 `docker compose --profile dummy up -d`, 직접 설치는 `.env`의 `DUMMY_DB_URL`을 확인한다(10절) |
| dummy 프로필에서 `Unknown database 'etf_dummy'` | 직접 설치한 MySQL에 10절의 `CREATE DATABASE etf_dummy`를 실행하지 않았다 |

## 10. 더미 DB (dummy 프로필)

배치 없이 ETF 목록·상세 화면을 개발할 때와 Issue·PR·문서에 올릴 스크린샷을 찍을 때 쓴다. 더미 DB와 `dummy` 프로필은 한 묶음이다. 운영에 쓸 `etf`와 데이터베이스가 따로 있고, `backend/dummy-data/`의 [더미 데이터](../../GLOSSARY.md)가 들어간다([ADR 0031](../adr/0031-separate-dummy-db.md)).

| 항목 | 값 |
| --- | --- |
| 데이터베이스 | `etf_dummy` (문자셋·정렬은 `etf`와 같다) |
| 주소 | Docker `localhost:3307`, 직접 설치 `localhost:3306` |
| 계정 | `etf`와 같은 계정(`backend/.env`의 `DB_USERNAME`, `DB_PASSWORD`) |
| 설정 | `application-dummy.yml`. 주소는 `.env`의 `DUMMY_DB_URL`, 없으면 Docker 주소 |

테이블과 더미 데이터는 어느 방식이든 BE를 켤 때 Flyway가 만든다. 직접 만들지 않는다.

### 더미 DB 띄우기

- Docker: `backend/`에서 실행한다. `mysql-dummy`는 dummy 프로필을 줄 때만 뜬다. 프로필 없이 `docker compose up -d`를 하면 `etf`만 뜬다.

    ```powershell
    docker compose --profile dummy up -d
    ```

- 직접 설치: 처음 한 번 Workbench root 연결의 SQL 편집기에서 실행한다(2절 A와 같은 방법). 그다음 `backend/.env`에 `DUMMY_DB_URL`을 적는다(`.env.example`의 주석 줄을 풀어 쓴다).

    ```sql
    CREATE DATABASE IF NOT EXISTS etf_dummy CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
    GRANT ALL PRIVILEGES ON etf_dummy.* TO 'etf'@'localhost';
    ```

    ```text
    DUMMY_DB_URL=jdbc:mysql://localhost:3306/etf_dummy?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
    ```

- `DUMMY_DB_URL=`처럼 값을 비워 두면 주소가 빈 값이 되어 실패한다. 쓰지 않으면 줄을 지우거나 주석으로 둔다.

### dummy 프로필로 BE 켜기

`backend/`에서 실행한다.

```powershell
$env:SPRING_PROFILES_ACTIVE="dummy"; .\mvnw.cmd spring-boot:run
```

- macOS·Linux는 `SPRING_PROFILES_ACTIVE=dummy ./mvnw spring-boot:run`. IDE는 실행 설정의 Active profiles에 `dummy`를 넣는다.
- 작업 폴더가 `backend/`가 아니면 Flyway가 `dummy-data/`를 찾지 못하고 경고(`Skipping filesystem location`)만 남긴 채 더미 데이터 없이 뜬다. IDE 실행 설정의 작업 폴더를 `backend/`로 둔다.
- 로그에 `Database: jdbc:mysql://localhost:3307/etf_dummy`(직접 설치는 3306)가 나오면 된다. 배치 자동 실행은 꺼져 있다(`etf.batch.enabled: false`).
- PowerShell은 같은 창에 `SPRING_PROFILES_ACTIVE`가 남는다. local로 돌아갈 때는 `Remove-Item Env:SPRING_PROFILES_ACTIVE`로 지우거나 새 창을 연다.

### 더미 데이터 고치기

- `backend/dummy-data/`의 `R__*.sql`만 고친다. 파일이 바뀌면 다음 실행 때 Flyway가 다시 적용한다.
- 다시 적용돼도 겹치지 않게 `INSERT ... ON DUPLICATE KEY UPDATE`로 쓴다. 다른 테이블이 가리키지 않는 행은 더미 행만 지우고 다시 넣어도 된다(예: `R__etf.sql`의 시세·구성종목). 실제 KRX·ETFro 값과 실제 종목명·종목코드는 쓰지 않는다.
- 더미 ETF(`R__etf.sql`)는 종목코드를 `D`와 숫자 5자리로 쓴다(실제 종목코드는 숫자로 시작한다). 화면 경우별 종목은 파일 첫머리 주석에 있다. 구성종목 코드는 종목명마다 하나라서 같은 종목명은 어느 ETF에서나 같은 코드다. 비교 후보 ETF(CMP-03)의 주요 종목 겹침은 이 코드로 센다. `DummyEtfDataTest`가 분류 규칙과 필요한 경우를 확인한다.
- 더미 ETF의 날짜는 고정하지 않는다. dummy 프로필은 BE를 켤 때의 기대 기준일을 공개 기준일로 두고, 직전 거래일과 함께 Flyway placeholder(`${trading_day_0}`~`${trading_day_5}`, `etf.flyway.trading-day-placeholders`)로 넘긴다. 그래서 날이 지나도 AI 추천 카드가 5거래일 만료([ADR 0028](../adr/0028-ai-card-stale-check-uses-price-and-etfro-date.md))로 사라지지 않는다. `R__etf.sql`에 날짜를 새로 쓸 때도 날짜를 직접 적지 않고 이 값에서 계산한다.
- 서버를 켤 때 DB에 저장된 휴장일과 설정된 휴장일 CSV를 함께 반영한다. 처음 켤 때도 CSV가 있으면 그 휴장일을 반영한다. 거래일 placeholder가 바뀌면 `R__etf.sql`을 다시 적용한다. 같은 날짜로 다시 시작해도 휴장일을 새로 추가하면 거래일이 달라질 수 있다. BE를 며칠 켜 둔 채로 쓰면 날짜가 다시 오래되므로, 시연·스크린샷 전에 BE를 다시 켠다.
- 더미 ETF 구성종목은 테마별(반도체, 2차전지, 배당 등)로 다르다. 채권·단기 자금·원자재·통화 ETF는 ETF마다 따로 둬 다른 ETF와 겹치지 않는다. 더미 임베딩(`R__etf_embedding.sql`)은 손으로 고치지 않고, 테스트 폴더의 `DummyEmbeddingSqlGenerator`가 GMS로 만든다. D00029·D00030은 관심 ETF 반영 대기·후보 제외를 확인하려고 임베딩을 비워 둔다.
- 더미 구성종목이나 기초지수명을 바꾸면 `DummyEmbeddingDataTest`가 실패한다. 그때 `backend/.env`에 `GMS_BASE_URL`과 `GMS_API_KEY`를 둔 사람이 `backend/`에서 다시 만든다. 둘 중 하나라도 비어 있으면 파일을 바꾸지 않고 실패한다.

    ```powershell
    $env:DUMMY_EMBEDDING_GENERATE="true"; $env:TEST_DB="local"; .\mvnw.cmd test -Dtest=DummyEmbeddingSqlGenerator "-Dsurefire.failIfNoSpecifiedTests=false"
    ```

    macOS·Linux는 `DUMMY_EMBEDDING_GENERATE=true TEST_DB=local ./mvnw test -Dtest=DummyEmbeddingSqlGenerator -Dsurefire.failIfNoSpecifiedTests=false`.
- 스키마(테이블)는 더미 폴더에 쓰지 않는다. 운영과 같은 `src/main/resources/db/migration/`에 V 마이그레이션으로 쓴다.

### 더미 DB 지우기

`etf`는 그대로 남는다.

- Docker: 컨테이너만 내리려면 `docker compose --profile dummy down`(`etf` 컨테이너도 함께 내려가지만 데이터는 볼륨에 남는다). 더미 데이터까지 지우려면 더미 볼륨만 지운다.

    ```powershell
    docker compose --profile dummy stop mysql-dummy
    docker compose --profile dummy rm -f mysql-dummy
    docker volume rm backend_mysql-dummy-data
    ```

    볼륨 이름 앞부분은 compose 프로젝트 이름(기본은 폴더 이름 `backend`)이다. `docker volume ls`로 확인한다. `docker compose --profile dummy down -v`는 `etf`의 `mysql-data` 볼륨까지 지우므로 쓰지 않는다.
- 직접 설치: root 연결에서 `DROP DATABASE etf_dummy;` 뒤 위의 `CREATE DATABASE` 줄만 다시 실행한다.
