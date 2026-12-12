# 서버 이전 체크리스트

시연은 노트북의 `http://localhost`에서 한다([ADR 0007](../adr/0007-single-server-docker-compose.md)). 이 문서는 나중에 서버(EC2 등)로 옮길 때 정하고 확인할 것을 한곳에 모은다. 옮길지는 ADR 0007 "다시 검토할 조건"으로 판단한다.

- 지금 노트북 시연 기준으로 정한 것은 아래 '지금 정한 것'에 있다. 서버로 옮겨도 바꾸지 않는다.
- 서버로 옮기기로 하면 '옮길 때 할 일'을 이슈로 만들고, 끝난 항목은 이 문서에 결과를 적는다.

## 지금 정한 것 (노트북 시연)

| 항목 | 정한 내용 | 원본 |
|---|---|---|
| 접속 주소 | Nginx를 거쳐 `http://localhost`. 외부에 노출되지 않는다 | ADR 0007, [architecture.md](architecture.md) |
| 공유 링크 미리보기 주소 | 시연용 백엔드 환경에 `SHARE_BASE_URL=http://localhost`를 설정한다. `/share/{code}` 응답의 `og:image`와 `og:url`이 시연 주소를 사용하는지 확인한다 | [architecture.md](architecture.md) |
| 경로 | Nginx가 `/api`와 `/share/{code}`를 Spring Boot로 넘기고, 그 밖의 경로는 Vue `index.html`로 돌려준다 | [architecture.md](architecture.md) |
| Refresh 쿠키 `Secure` | 그대로 둔다. Chrome·Edge·Firefox는 `http://localhost`를 보안 출처로 보아 `Secure` 쿠키를 저장한다. 시연 브라우저는 Chrome으로 고정한다 | [auth.md](auth.md) |
| 카카오 로그인 리다이렉트 | `http://localhost/…`(시연)와 `http://localhost:5173/…`(로컬 개발)를 등록한다 | [auth.md](auth.md) |
| 카카오 연결 끊기 알림 (MVP-A06) | 카카오 서버가 우리 서버로 보내는 요청이라 노트북에는 오지 않는다. 처리 로직은 카카오 형식의 요청을 직접 보내는 통합 테스트로 확인한다. 시연에서 탈퇴는 서비스 안의 회원 탈퇴로 보여준다 | [auth.md](auth.md), MVP-A06 |
| 접근 제한 | 외부에 노출되지 않으므로 따로 두지 않는다. 발표자 화면으로만 시연해 데이터 제공처의 비공개 시연 조건을 지킨다 | [auth.md](auth.md) 06, [sources.md](../data/sources.md) |
| HTTPS·도메인·CD | 하지 않는다 | ADR 0007 |

## 옮길 때 할 일

### 서버와 주소

- [ ] 서버 사양과 제공처를 정한다(SSAFY 제공 EC2 여부, 비용).
- [ ] 도메인을 정하고 Nginx에 HTTPS 인증서를 붙인다.
- [ ] 환경변수(카카오 리다이렉트, FE 주소, 비밀 값)를 서버 값으로 넣는다. 비밀 값은 [auth.md](auth.md) 06 '비밀 값 관리'를 따른다.

- [ ] Nginx 설정을 만들 때 `/share/{code}`를 Spring Boot로 넘긴다([architecture.md](architecture.md)). 2026-12-11 현재 저장소에 Nginx·compose 설정이 없다(#134에서 확인).
- [ ] 환경변수 `SHARE_BASE_URL`(공유 링크 미리보기의 FE 주소)을 서버 주소로 넣는다. 변수를 설정하지 않거나 `.env`의 해당 행을 주석 처리하면 비밀번호 재설정 링크에 적용된 `auth.password-reset.link-base-url` 값을 쓴다.

### 접근 제한

- [ ] 팀원·평가자만 접속하게 하는 방식을 정한다(예: IP 허용 목록, 팀 전용 VPN. Nginx 기본 인증은 JWT `Authorization` 헤더와 충돌해 제외했다, [ADR 0007](../adr/0007-single-server-docker-compose.md)). 데이터 제공처가 허용한 범위(지정된 인원에게 시연)를 넘지 않아야 한다([sources.md](../data/sources.md) 이용 범위).
- [ ] 접근 제한이 `/share/{code}` 공유 링크와 카카오 콜백 경로를 막지 않는지 확인한다. 막으면 공유 미리보기와 카카오 로그인·연결 끊기 알림이 동작하지 않는다.

### 카카오

- [ ] 카카오 디벨로퍼스에 서버 주소의 리다이렉트 URI를 추가한다.
- [ ] 연결 끊기 알림 주소(`/api/v1/auth/kakao/unlink-callback`)를 카카오 콘솔의 연결 해제 웹훅에 HTTPS 주소로 등록하고, 카카오에서 실제 연결 끊기를 해서 알림이 오는지 확인한다. `KAKAO_ADMIN_KEY`가 대표 어드민 키인지, 카카오가 GET·POST 중 무엇으로 보내는지, 회원이 지워지고 200으로 답하는지 함께 본다. 방화벽(ACL)을 쓰면 카카오 IP를 허용한다(#158).
- [ ] 연결 끊기 알림의 재가입 경합(알림이 닿기 전의 재가입이 지워질 수 있음, 연결을 끊기 전 받은 가입용 쿠키로 가입할 수 있음)과 삭제 실패 시 재전송이 없는 점을 실제 사용자를 받는 환경에서도 수용할지 다시 판단한다. 수동 복구(로그의 `receivedAt` 이하로 연결된 회원만 삭제)를 계속 쓸지, 미완료 알림을 저장해 다시 처리할지 정한다([auth.md](auth.md) 04, #158).
- [ ] 탈퇴 연결 끊기의 위험 수용(재가입 경합, 수동 재요청 금지)을 실제 사용자를 받는 환경에서도 유지할지 다시 판단한다. 함께 국내 삭제 커밋 직후 서버가 멈춰 나가지 못한 연결 끊기를 기록해 다시 시도할지 정한다. 다시 시도하려면 같은 카카오 회원번호의 재가입과 겹치지 않게 해야 한다([auth.md](auth.md) 04, #139).

### 쿠키·공유 링크

- [ ] HTTPS에서 Refresh 쿠키 발급·재발급과 로그아웃을 확인한다.
- [ ] `/share/{code}`가 서버 도메인에서 공유 미리보기(OG 메타)를 내려주는지 확인한다.

### 배포 운영

- [ ] CD(develop 머지 시 자동 배포)를 붙일지 정한다(선택).
- [ ] 배포 승인 절차와 버전 태그 규칙을 정한다.
- [ ] 배포는 배치 시간대(08:30~13:00)를 피한다(ADR 0007).
- [ ] 백업·복원 방식과 복원 뒤 세션 정리를 정한다. 노트북 시연에서는 백업하지 않는다([ADR 0029](../adr/0029-no-db-dump-restore.md)).
- [ ] 자동 배치 실행을 설정으로 켜고, 서버 시간대와 `@Scheduled` 시간대를 확인한다([data-pipeline.md](data-pipeline.md) 시간대).

## 변경 이력

- 2026-12-11: 연결 끊기 알림 수신 확인 항목에 HTTPS·대표 어드민 키·메서드 확인과 재가입 경합 재검토를 더했다(#158).
- 2026-12-11: Nginx `/share` 프록시와 `SHARE_BASE_URL` 확인 항목을 더했다(#134).
- 2026-12-06: 작성. ADR 0007·auth·architecture·미결 목록 B에 흩어진 서버 이전 항목을 모았다.
