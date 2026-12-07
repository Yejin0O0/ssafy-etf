---
description: 로컬 AI 리뷰를 돌리고 템플릿대로 PR을 올린다
argument-hint: (없음)
allowed-tools: Read, Bash(git status:*), Bash(git log:*), Bash(git diff:*), Bash(git push:*), Bash(git branch:*), Bash(git symbolic-ref:*), Bash(git remote:*), Bash(gh issue view:*), Bash(gh pr create:*), Bash(gh pr view:*), Bash(npm run:*), Bash(./mvnw:*)
---

현재 브랜치로 PR을 올린다. 규칙은 CONTRIBUTING.md의 "Pull Request 작성과 리뷰"를 따른다.

커밋 메시지, Issue·PR 본문, 댓글에 Claude·AI 생성 표시(`Co-Authored-By`, "Generated with Claude Code", 세션 링크 등)를 넣지 않는다.

## 1. 확인

1. 브랜치 이름 `feature/<번호>-…`에서 Issue 번호를 읽는다. 형식이 다르면 묻고 멈춘다.
2. 커밋하지 않은 변경이 없는지 본다.
3. 변경한 영역의 검사와 테스트를 실행한다. FE: `frontend/`에서 `npm run check:lint`, `npm run type-check`, `npm run test:unit -- --run`. BE: `backend/`에서 `./mvnw verify`(Windows는 `.\mvnw.cmd verify`). 실패하면 PR을 올리지 않고 결과를 보여 준다.
4. 변경 줄 수(`git diff --stat <기준 브랜치>...HEAD`)가 300줄 이상이면 알리고, 나눌지 묻는다.

## 2. AI 리뷰 (로컬)

1. CONTRIBUTING.md의 "스킬" 표대로 리뷰한다.
   - 모든 PR: code-review 플러그인, CodeRabbit(`/coderabbit:code-review`). CodeRabbit이 설치·로그인돼 있지 않거나 사용 제한에 걸리면 건너뛰고, 결과 줄에 그 사실을 적는다.
   - 예외 처리가 핵심인 변경: pr-review-toolkit의 silent-failure-hunter도 돌린다.
2. 지적을 보여 주고, 무엇을 고칠지 사용자가 고르게 한다. 고친 것은 커밋한다.
3. 결과를 한 줄로 만든다. 예: `AI 리뷰: code-review 2건 수정 / CodeRabbit 1건 보류(이유)`

## 3. PR

1. 브랜치를 push한다(`git push -u origin HEAD`).
2. `.github/pull_request_template.md`를 채워 본문을 만든다.
   - 관련 Issue: `Closes #<번호>`
   - 테스트: 실제로 돌린 명령과 결과. 완료 조건마다 어떤 테스트가 확인하는지 적는다.
   - 리뷰 요청 사항: 위 AI 리뷰 한 줄
   - 해당 없는 섹션(API 변경 등)은 지운다. 체크리스트는 실제로 한 것만 체크한다.
3. 제목은 `[Type] 작업 내용 (#번호)`, base는 원격 기본 브랜치, 라벨은 Issue와 같게 해서 올린다.
   `gh pr create --base <기준 브랜치> --title "..." --label <라벨> --assignee @me --body-file <임시 파일>`
4. PR 링크를 보여 주고, 팀원 1명에게 리뷰를 요청하라고 알려 준다.
