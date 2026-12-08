---
요구사항 ID: "MVP-C02"
대분류: "커뮤니티"
중분류: "게시글"
소분류: "상세"
기능: "글 상세 댓글 수 집계 수정"
기능 설명: "댓글이 없는 글을 상세 조회하면 댓글 수가 0으로 내려온다."
제한사항: "MVP-C02를 따른다. 삭제된 댓글은 세지 않는다."
접근권한: "전체(비회원 포함)"
기획범위: "MVP"
_status: ready-for-agent
_blocked_by: []
---

# 글 상세 댓글 수 집계 수정

## 무엇을 만드는가

- `PostMapper.xml`의 `findPostById`가 `COUNT(CASE WHEN c.deleted_at IS NULL THEN 1 END)`로 댓글 수를 센다. 댓글이 없는 글은 LEFT JOIN으로 댓글 컬럼이 모두 NULL인 행 하나가 생기고, `c.deleted_at IS NULL`이 참이라 1로 집계된다.
- 글 목록 공통 SQL(`postListRows`)처럼 `THEN c.id END`로 바꿔 실제 댓글이 있을 때만 센다.
- 현재 Mapper 통합 테스트가 없어 단위 테스트로는 드러나지 않는다. DB를 쓰는 Mapper 테스트로 고정한다.

## 수용 기준

- [ ] 댓글이 없는 글을 상세 조회하면 `commentCount`가 0이다.
- [ ] 댓글 2개 중 1개를 삭제한 글은 `commentCount`가 1이다.
- [ ] 글 목록의 댓글 수와 같은 글의 상세 댓글 수가 같다.

## Comments

- 2026-12-08: PR #50(#47 회원 페이지) 리뷰에서 발견했다. 글 상세(#03) 구현 때부터 있던 문제라 #50 범위에서 고치지 않고 따로 뺐다. #50은 목록 쪽 공통 SQL만 고쳤다.
