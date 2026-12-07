---
description: Issue 번호로 작업 브랜치를 만들고 수용 기준으로 TDD를 시작한다
argument-hint: <Issue 번호> (예: 12)
allowed-tools: Read, Bash(gh issue view:*), Bash(git fetch:*), Bash(git switch:*), Bash(git pull:*), Bash(git status:*), Bash(git symbolic-ref:*), Bash(git remote:*)
---

Issue #$ARGUMENTS 작업을 시작한다.

커밋 메시지, Issue·PR 본문, 댓글에 Claude·AI 생성 표시(`Co-Authored-By`, "Generated with Claude Code", 세션 링크 등)를 넣지 않는다.

## 1. 브랜치

1. `git status`로 커밋하지 않은 변경이 있는지 본다. 있으면 어떻게 할지 묻고 멈춘다.
2. `gh issue view $ARGUMENTS`로 제목·완료 조건·참고 자료를 읽는다.
3. 기준 브랜치는 원격의 기본 브랜치다. `git remote set-head origin --auto` 후 `git symbolic-ref refs/remotes/origin/HEAD`로 확인한다.
4. 기준 브랜치를 최신으로 받고 `feature/$ARGUMENTS-<작업 내용>` 브랜치를 만든다. 작업 내용은 Issue 제목을 영문 소문자·하이픈으로 줄인다. (예: `feature/12-email-login`)

## 2. 테스트 계획

1. CLAUDE.md의 "작업별로 볼 문서"에서 이 기능에 맞는 requirements와 컨벤션(FE는 frontend.md 9절, BE는 backend.md 8절)을 읽는다.
2. Issue의 완료 조건마다 테스트 하나 이상을 짝지어 목록으로 보여 준다. 테스트 이름은 GLOSSARY 용어를 쓴다.
3. 완료 조건이 테스트로 옮길 수 없게 적혀 있으면(관찰 가능한 결과가 아니면) 임의로 해석하지 않고 묻는다.

사용자가 목록을 확인하면 다음으로 넘어간다.

## 3. TDD

superpowers의 test-driven-development 스킬로 진행한다. 완료 조건 하나씩:

1. 실패하는 테스트를 쓰고, 실행해서 **기대한 이유로** 실패하는 것을 확인한다.
2. 통과할 만큼만 구현하고, 테스트를 다시 실행한다.
3. 필요하면 정리(리팩터링)하고 테스트를 다시 실행한다.
4. 커밋한다. 형식은 `type: 작업 내용`(CONTRIBUTING.md "Commit Message 규칙").

모든 완료 조건을 마치면 변경한 영역의 lint·type-check·전체 테스트를 돌리고, 다음 명령(`/pr`)을 알려 준다.
