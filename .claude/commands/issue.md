---
description: .scratch 이슈 초안을 GitHub Issue로 올리고 초안을 지운다
argument-hint: <초안 경로> (예: .scratch/auth/issues/04-email-login.md)
allowed-tools: Read, Bash(gh issue create:*), Bash(gh issue view:*), Bash(git rm:*)
---

초안 `$ARGUMENTS`를 GitHub Issue로 올린다. 규칙은 [docs/agents/issue-tracker.md](../../docs/agents/issue-tracker.md)의 "GitHub Issue로 올리기"를 따른다.

커밋 메시지, Issue·PR 본문, 댓글에 Claude·AI 생성 표시(`Co-Authored-By`, "Generated with Claude Code", 세션 링크 등)를 넣지 않는다.

1. 초안 파일과 issue-tracker.md를 읽는다. 경로가 없으면 사용자에게 묻고 멈춘다.
2. `_blocked_by`에 아직 Issue로 올라가지 않은 초안이 있으면 그 사실을 알리고, 계속할지 묻는다.
3. 기능 개발 Issue 템플릿(`.github/ISSUE_TEMPLATE/feature.md`) 형식으로 본문을 만든다.
   - 작업 배경 및 목표: 요구사항 ID, 기능 설명, 제한사항
   - 작업 내용: 초안의 "무엇을 만드는가"
   - 완료 조건: 초안의 수용 기준을 그대로 체크리스트로 옮긴다. 이 항목이 TDD의 테스트 목록이 된다.
   - 참고 자료: 선행 이슈 `#N`, 초안에 적힌 API(메서드·경로)
   - frontmatter는 본문에 넣지 않는다.
4. 제목은 `[Feat] <기능>`, 라벨은 `feat`(기능이 아니면 CONTRIBUTING.md의 라벨 표에서 고른다), 담당자는 `@me`로 올린다.
   `gh issue create --title "..." --label feat --assignee @me --body-file <임시 파일>`
5. 올린 Issue를 `gh issue view`로 열어 요구사항 ID·수용 기준·API·선행 이슈가 빠지지 않았는지 확인한다.
6. 초안 파일을 `git rm`으로 지운다. 커밋은 하지 않는다(다음 작업 브랜치의 첫 커밋에 같이 넣는다).
7. Issue 번호와 링크, 다음 명령(`/start <번호>`)을 알려 준다.
