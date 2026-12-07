---
description: 이슈 초안 하나로 Issue → 브랜치 → TDD → AI 리뷰 → PR까지 이어서 진행한다
argument-hint: <초안 경로> (예: .scratch/auth/issues/04-email-login.md)
allowed-tools: Read, Edit, Write, Bash(gh issue create:*), Bash(gh issue view:*), Bash(gh pr create:*), Bash(gh pr view:*), Bash(git status:*), Bash(git log:*), Bash(git diff:*), Bash(git fetch:*), Bash(git switch:*), Bash(git pull:*), Bash(git rm:*), Bash(git add:*), Bash(git commit:*), Bash(git push:*), Bash(git branch:*), Bash(git symbolic-ref:*), Bash(git remote:*), Bash(npm run:*), Bash(./mvnw:*)
---

초안 `$ARGUMENTS` 하나를 PR까지 이어서 진행한다. 단계별 규칙은 같은 폴더의 명령 파일을 그대로 따르고, 이 파일은 순서와 멈추는 곳만 정한다.

커밋 메시지, Issue·PR 본문, 댓글에 Claude·AI 생성 표시(`Co-Authored-By`, "Generated with Claude Code", 세션 링크 등)를 넣지 않는다.

- 이슈 올리기: [issue.md](issue.md)
- 브랜치와 TDD: [start.md](start.md)
- 검사, AI 리뷰, PR: [pr.md](pr.md)

## 멈추는 곳

사람 확인이 필요한 곳은 **테스트 목록 확인 한 번**이다. 아래 경우에도 멈추고 묻는다. 그 밖에는 묻지 않고 다음 단계로 넘어간다.

- 시작할 때 커밋하지 않은 변경이 있다.
- 초안의 `_blocked_by`에 아직 끝나지 않은 선행 작업이 있다.
- 완료 조건이 테스트로 옮길 수 없게 적혀 있다.
- 검사·테스트가 실패했고, 원인이 이번 변경 밖에 있거나 두 번 고쳐도 통과하지 않는다.

## 순서

1. **확인**: `git status`로 깨끗한지 보고, 초안과 [issue.md](issue.md)를 읽는다.
2. **Issue**: issue.md의 3~5단계대로 Issue를 올린다. 초안 파일은 아직 지우지 않는다.
3. **브랜치**: start.md의 "1. 브랜치"대로 원격 기본 브랜치에서 `feature/<번호>-<작업 내용>`을 만든다.
4. **초안 정리**: 새 브랜치에서 초안을 `git rm`하고 `chore: #<번호> 이슈 초안 정리`로 커밋한다.
5. **테스트 계획 — 여기서 멈춘다**: start.md의 "2. 테스트 계획"대로 완료 조건과 테스트를 짝지은 목록을 보여 주고, 사용자가 확인하거나 고칠 때까지 기다린다.
6. **TDD**: start.md의 "3. TDD"대로 완료 조건 하나씩 실패 테스트 → 구현 → 커밋을 반복한다.
7. **검사**: pr.md의 "1. 확인"대로 검사·테스트를 돌린다. 이번 변경 때문에 실패하면 고치고 다시 돌린다.
8. **AI 리뷰**: pr.md의 "2. AI 리뷰"대로 돌린다. 이번 PR에서 생긴 버그와 컨벤션 위반은 고쳐서 커밋하고, 그 밖의 지적은 고치지 않고 PR의 '리뷰 요청 사항'에 보류 이유와 함께 적는다.
9. **PR**: pr.md의 "3. PR"대로 올린다.
10. **마무리**: Issue·PR 링크, 완료 조건별 테스트, AI 리뷰 결과 한 줄을 보여 주고, 팀원 1명에게 리뷰를 요청하라고 알린다.

리뷰와 머지는 사람이 한다. 이 명령은 PR을 승인하거나 머지하지 않는다.
