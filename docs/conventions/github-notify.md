# GitHub 이슈·PR 알림 연동

> 원본: 노션 「GitHub 이슈 PR 알림 연동」 (2026-12-03 내보내기에서 이전)

> 워크플로 파일은 [`.github/workflows/mm-notify.yml`](../../.github/workflows/mm-notify.yml)에 있다.

GitHub 저장소에서 Issue·PR·리뷰 이벤트가 발생하면 GitHub Actions가 Mattermost 채널로 알림을 보냅니다. 알림에는 이벤트 종류, 라벨, 작성자, Issue/PR 번호와 제목이 포함되며, 확인이 필요한 팀원은 Mattermost 멘션으로 알림을 받습니다.

>
> **요약**
>
> - Mattermost GitHub 플러그인은 서버 관리자 설치가 필요해 사용할 수 없으므로, **GitHub Actions + Incoming Webhook** 방식으로 구성합니다.
> - 워크플로 파일: `.github/workflows/mm-notify.yml`
> - 필요한 설정: Secret `MM_WEBHOOK_URL`, `MM_USER_MAP`

## ▫️ 알림 구성

알림 1건은 **본문 한 줄**과 **카드**로 구성됩니다. 멘션과 해시태그는 본문에 있어야 Mattermost 알림과 검색이 동작하므로 카드 바깥에 둡니다.

| 위치 | 내용 | 비고 |
| --- | --- | --- |
| 본문 | 이벤트 종류 · 멘션 · 라벨 | 라벨은 `#feat`처럼 해시태그로 표시되며, 클릭하면 같은 라벨의 알림만 모아 볼 수 있습니다. |
| 카드 색 막대 | 이벤트 상태 | 아래 색상 기준 참고 |
| 카드 제목 | `[저장소#번호] 제목` | 클릭하면 해당 Issue/PR/리뷰로 이동합니다. |
| 카드 본문 | `by 행동한 사람 · 브랜치` | `by`는 해당 이벤트를 발생시킨 사람입니다. (머지한 사람, 리뷰어 등) 브랜치는 PR 알림에만 표시됩니다. |
| 카드 필드 | 작성자 · 담당 | 작성자는 Issue/PR을 처음 생성한 사람으로 이름만 표시합니다. PR 담당자는 매핑된 Mattermost 아이디가 있으면 `@아이디` 형태로 표시될 수 있습니다. 알림 대상은 본문의 멘션을 기준으로 합니다. |

## ▫️ 알림 상황

| 이벤트 | 알림 문구 | 색상 | 멘션 대상 |
| --- | --- | --- | --- |
| Issue 생성 | 📝 새 이슈 | 파랑 | 생성 시 지정된 담당자 |
| Issue 담당자 지정 (생성 이후) | 👉 이슈 담당자 지정 | 파랑 | 지정된 담당자 |
| Issue 닫힘 | ✅ 이슈 닫힘 | 보라 | - |
| Issue 재오픈 | 🔁 이슈 다시 열림 | 파랑 | - |
| PR 생성 | 🚀 새 PR | 파랑 | 지정된 리뷰어 전원 |
| Draft → Ready 전환 | 🚀 PR 리뷰 준비 완료 | 파랑 | 지정된 리뷰어 전원 |
| 리뷰어 추가 지정 (생성 이후) | 👀 리뷰 요청 | 노랑 | 추가된 리뷰어 |
| 리뷰 승인 | ✅ 리뷰 승인 | 초록 | PR 작성자 |
| 변경 요청 | ⚠️ 변경 요청 | 주황 | PR 작성자 |
| 리뷰 코멘트 | 💬 리뷰 코멘트 | 회색 | PR 작성자 |
| PR 머지 | 🎉 PR 머지됨 | 보라 | PR 작성자 (본인이 머지한 경우 제외) |
| PR 닫힘 (머지 없이) | ❌ PR 닫힘 | 회색 | - |
| PR 재오픈 | 🔁 PR 다시 열림 | 파랑 | - |

### 알림을 보내지 않는 경우

- Draft PR 생성 및 Draft 상태에서의 리뷰어 지정 — Ready로 전환할 때 한 번에 알립니다.
- Issue/PR 생성 후 15초 미만에 발생한 담당자·리뷰어 지정 이벤트는 중복 방지를 위해 생략합니다. 생성 시 지정이 아니라 생성 후 별도로 지정한 경우에도 적용됩니다. 생성 알림에 그 사람이 포함되지 않았다면 별도 지정 멘션을 받지 못할 수 있습니다.
- PR 작성자가 자신의 PR에 남긴 리뷰 답글
- 팀 단위 리뷰 요청

## ▫️ 알림 예시

`@`로 표시된 사람은 Mattermost 알림을 받습니다. `┃` 줄은 카드 내부, 색 네모는 카드 색 막대를 의미합니다.

### Issue

```text
📝 새 이슈 → @lee.mm  #fix
🟦 [repo#34] [Fix] 로그인 오류 수정
┃ by kim.mm
┃ 작성자: kim.mm

👉 이슈 담당자 지정 → @lee.mm  #fix
🟦 [repo#34] [Fix] 로그인 오류 수정
┃ by kim.mm
┃ 작성자: kim.mm

✅ 이슈 닫힘  #fix
🟪 [repo#34] [Fix] 로그인 오류 수정
┃ by lee.mm
┃ 작성자: kim.mm
```

### Pull Request

```text
🚀 새 PR → @kim.mm @lee.mm  #feat
🟦 [repo#13] [Feat] 로그인 기능 구현 (#12)
┃ by yejin.mm · feature/12-user-login → develop
┃ 작성자: yejin.mm   담당: @yejin.mm

👀 리뷰 요청 → @lee.mm  #feat
🟨 [repo#13] [Feat] 로그인 기능 구현 (#12)
┃ by yejin.mm · feature/12-user-login → develop
┃ 작성자: yejin.mm

🎉 PR 머지됨 → @yejin.mm  #feat
🟪 [repo#13] [Feat] 로그인 기능 구현 (#12)
┃ by kim.mm · feature/12-user-login → develop
┃ 작성자: yejin.mm

❌ PR 닫힘  #feat
⬜ [repo#13] [Feat] 로그인 기능 구현 (#12)
┃ by yejin.mm · feature/12-user-login → develop
┃ 작성자: yejin.mm
```

### Review

```text
✅ 리뷰 승인 → @yejin.mm  #feat
🟩 [repo#13] [Feat] 로그인 기능 구현 (#12)
┃ by kim.mm
┃ 작성자: yejin.mm

⚠️ 변경 요청 → @yejin.mm  #feat
🟧 [repo#13] [Feat] 로그인 기능 구현 (#12)
┃ by lee.mm
┃ 작성자: yejin.mm

💬 리뷰 코멘트 → @yejin.mm  #feat
⬜ [repo#13] [Feat] 로그인 기능 구현 (#12)
┃ by kim.mm
┃ 작성자: yejin.mm
```

## ▫️ 설정 방법

1. **Mattermost Incoming Webhook 생성**
메인 메뉴 → 통합(Integrations) → Incoming Webhooks → 추가에서 알림을 받을 채널을 선택하고 Webhook URL을 복사합니다. 메뉴가 보이지 않으면 권한이 없는 것이므로 관리자에게 Webhook 생성을 요청합니다.
2. **Secret 등록**
저장소 Settings → Secrets and variables → Actions → **Secrets** 탭에서 `MM_WEBHOOK_URL`을 이름으로, 복사한 Webhook URL을 값으로 등록합니다.
3. **멘션 매핑 등록**
같은 **Secrets** 탭에서 `MM_USER_MAP`을 등록합니다. 값은 GitHub 아이디와 Mattermost 아이디를 짝지은 JSON입니다. 매핑되지 않은 팀원은 GitHub 아이디만 표시되고 알림을 받지 않습니다.
4. **워크플로 파일 추가**
[워크플로 파일](../../.github/workflows/mm-notify.yml)이 기본 브랜치인 `develop`에 있어야 합니다. Issue 이벤트 워크플로는 기본 브랜치에 있는 파일 기준으로 실행됩니다.

**MM_USER_MAP 예시**

```json
{"yejin-gh":"yejin.mm","kim-gh":"kim.mm","lee-gh":"lee.mm"}
```

### 동작 확인

테스트 Issue를 생성했다가 닫아 알림이 오는지 확인합니다. 알림이 오지 않으면 저장소 **Actions** 탭에서 `Mattermost Notify` 실행 로그를 확인합니다. 대부분 Secret 이름 오타나 Webhook URL 문제입니다.

## ▫️ 워크플로 파일

[`.github/workflows/mm-notify.yml`](../../.github/workflows/mm-notify.yml)에 있다. 고칠 때는 이 파일을 고친다.

## ▫️ 참고 사항

- **fork 저장소의 PR은 지원하지 않습니다.** fork에서 올라온 PR 이벤트에는 Secret이 전달되지 않아 알림이 전송되지 않습니다. 팀원은 같은 저장소에서 작업 브랜치를 생성해 PR을 작성합니다.
- **라벨 해시태그 변환:** 라벨의 공백·하이픈 등은 `_`로 바뀝니다. 예: `good first issue` → `#good_first_issue`
- **단체 멘션 방지:** Issue/PR 제목에 `@channel`, `@all` 등이 포함되어도 멘션이 동작하지 않도록 처리합니다.
- **팀원 추가 시** `MM_USER_MAP` Secret에 GitHub 아이디와 Mattermost 아이디를 추가합니다. Secret 값은 다시 볼 수 없으므로 기존 팀원을 포함한 JSON 전체를 새로 입력합니다. 워크플로 파일은 수정하지 않아도 됩니다.
