# 0005. 기술 스택 : Vue 3 · Spring Boot · MySQL

- 상태: Accepted
- 날짜: 2026-11-30
- 영역: Architecture
- 담당: 윤예진
- 관련: ADR 0006, ADR 0008, ADR 0009, ADR 0010, ADR 0015, ADR 0016, ADR 0017
- 참고: <https://vuejs.org/guide/introduction.html>

> 원본: 노션 「기술 스택 Vue 3 · Spring Boot · MySQL」 (2026-12-03 내보내기에서 이전)

## 맥락

- SSAFY 교육 과정의 표준 스택을 기반으로 한다.
- 팀원이 기능을 하나씩 FE부터 BE까지 맡는다. 누가 어느 쪽 코드를 열어도 같은 기준으로 읽고 리뷰할 수 있어야 한다. AI가 만든 코드도 같은 기준으로 리뷰한다.
- 서비스는 외부 ETF 데이터를 수집해 저장하고, 조건 조회·정렬로 목록과 추천을 보여 주는 구조다. 데이터는 종목, 기준일별 시세, 회원, 관심 ETF처럼 형태가 정해져 있고 서로 관계가 있다.
- FE는 BE가 만든 API 명세에서 타입을 생성해 쓴다.

## 결정

FE는 Vue 3, BE는 Spring Boot, DB는 MySQL을 팀 공통 스택으로 둔다. 스택 안에서 서비스에 맞게 정한 내용은 각 ADR에 기록한다.

| 영역 | 대안과 비교한 이유 | 관련 ADR |
| --- | --- | --- |
| Vue 3 | React와 비교해 라우터·상태 관리가 공식 라이브러리(Vue Router, Pinia)로 정해져 있다. React는 상태 관리(Redux, Zustand, Jotai 등)와 라우터(React Router, TanStack Router 등)부터 팀이 골라야 한다. 반응성이 의존성을 자동으로 추적해, React의 `useEffect` 의존성 배열이나 `useMemo`·`useCallback` 누락 같은 실수가 구조적으로 적다. 단일 파일 컴포넌트(SFC)는 template·script·style이 한 파일에 정해진 순서로 있어, 작성자가 달라도 리뷰할 때 구조가 일정하다 | [FE 서버 상태 관리 : TanStack Query](0015-tanstack-query-server-state.md), [FE API 호출 : openapi-typescript + axios](0016-openapi-typescript-axios.md), [개발 환경 연결 : Vite 프록시 + /api 상대 경로](0017-vite-proxy-relative-api-path.md) |
| Spring Boot | Node(NestJS)와 비교해 스케줄링(`@Scheduled`), 캐시 추상화(`@Cacheable`), 보안 필터, 입력 검증(`@Valid`)이 한 프레임워크의 공식 모듈로 들어 있다. Node는 각 기능을 라이브러리로 골라 조합해야 한다. springdoc으로 코드에서 OpenAPI 명세가 바로 나와 FE 타입 생성 흐름과 이어진다 | [서버 구성 : 단일 Spring Boot + @Scheduled 배치](0006-single-spring-boot-with-scheduled-batch.md), [인증 : JWT + Refresh 토큰 DB 저장 + Rotation](0009-jwt-refresh-token-rotation.md), [API 명세 작성 방식 : 코드 우선 + 구현 PR 하나](0010-code-first-api-spec.md) |
| MySQL | MongoDB와 비교해 종목·시세 이력·회원·관심 ETF가 서로 관계가 있는 정형 데이터라, 조인과 외래 키·유니크 제약을 쓰는 관계형 DB가 맞다. PostgreSQL과는 이 서비스에 필요한 기능(기준일 범위 조회, 조건 정렬, 기간 집계)에서 차이가 없다 | [BE 데이터 접근 : MyBatis](0008-mybatis-for-data-access.md) |

## 검토한 선택지

| 후보 | 장점 | 단점 |
| --- | --- | --- |
| **Vue 3 · Spring Boot · MySQL (채택)** | 위 표의 비교 이유. 팀원 전원이 같은 교육 과정을 거쳐 숙련도가 비슷하다 | TanStack Query 등 일부 라이브러리는 React 쪽 자료가 더 많다 |
| FE를 React로 | 생태계와 참고 자료가 가장 많다 | 상태 관리·라우팅 도구를 팀이 따로 정해야 한다. Hook 의존성 관리에서 작성자마다 실수가 달라지기 쉽다 |
| BE를 Node(NestJS)로 | FE와 같은 언어(TypeScript)를 쓴다 | 스케줄링·캐시·검증을 라이브러리로 조합해야 한다 |
| BE를 Python(FastAPI)으로 | 데이터 수집과 위험 수준 계산에 쓸 데이터 처리 라이브러리(pandas 등)가 강하다 | 스케줄링·인증 등을 따로 조합해야 한다. 이 서비스의 계산은 SQL 집계와 Java로 처리할 수 있는 수준이다 |
| DB를 MongoDB로 | 스키마 변경이 자유롭다 | 관계가 있는 데이터를 조인 없이 다뤄야 하고, 중복 적재를 막는 제약을 DB에 걸기 어렵다 |
| DB를 PostgreSQL로 | 분석 쿼리와 확장 기능이 풍부하다 | 이 서비스에 필요한 기능에서는 MySQL과 차이가 없다 |

## 결과

- 스택을 두고 논의할 시간을 서비스 구조에 맞는 세부 결정(관련 ADR)에 쓴다.
- 기능 단위로 FE와 BE를 함께 맡아도 다른 사람의 코드를 같은 기준으로 리뷰할 수 있다.
- 모르는 부분이 생기면 팀 내에서 바로 물어보고 해결할 수 있다.

## 다시 검토할 조건

- 위험 수준 계산 등 데이터 처리 로직이 SQL·Java로 다루기 어려울 만큼 복잡해지면, 해당 부분만 Python으로 분리하는 것을 검토한다.
- 분석 쿼리 비중이 크게 늘면 PostgreSQL을 검토한다.

## 변경 이력

- 2026-11-30: 초안 작성
- 2026-11-30: 결정 표를 '서비스에 맞는 이유'에서 '대안과 비교한 이유'로 다시 작성. 선택지에 NestJS·FastAPI·MongoDB 추가
- 2026-12-03: 노션에서 레포로 옮김. 머리말 형식을 맞춤
