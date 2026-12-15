"""AI가 쓴 리뷰 JSON을 검사하고 예진 계정으로 PR 리뷰를 게시한다.

review-on-request.yml에서 실행한다. 환경 변수: REVIEW_FILE, PR_NUMBER, HEAD_SHA, BASE_REF, REPO, GH_TOKEN.
"""

import datetime
import json
import os
import re
import subprocess
import sys

REVIEWER = "Yejin0O0"
# AI 작성 표시는 서명·푸터 줄만 막는다. 리뷰 내용에서 제품 이름(Claude Code 등)을 말하는 것은 허용한다.
BANNED = re.compile(r"^[\s_*>]*(?:🤖|generated (?:with|by)\b|co-authored-by:)", re.IGNORECASE | re.MULTILINE)
GRADE = re.compile(r"^\s*P([123])\s*·")
# 리뷰는 예진 계정으로 올라가므로 예진을 부르는 말("예진님", @Yejin0O0 멘션)이 있으면 작성자를 착각한 것이다.
# GitHub 사용자 이름에는 -가 들어갈 수 있어, 뒤에 영문·숫자·_·-가 이어지면 다른 사용자로 본다(한글은 이어져도 예진 멘션).
# 접미사 문자 집합은 대소문자 무시를 꺼서 켈빈 기호(U+212A) 같은 비ASCII 문자를 영문으로 보지 않는다.
# 422 재시도 때 경로는 `{path}:{line}` 형태로 본문에 들어가므로, 줄바꿈·제어 문자·백틱이 든 경로는 받지 않는다.
UNSAFE_PATH = re.compile(r"[\x00-\x1f\x7f`]")
SELF_ADDRESS = re.compile(r"예진\s*님|@Yejin0O0(?!(?-i:[A-Za-z0-9_-]))", re.IGNORECASE)


def gh(*args, payload=None):
    result = subprocess.run(
        ["gh", "api", *args],
        input=json.dumps(payload) if payload is not None else None,
        capture_output=True,
        text=True,
    )
    return result.returncode, result.stdout, result.stderr


def fail(message):
    print(f"::error::{message}")
    sys.exit(1)


def load_review(path):
    try:
        with open(path, encoding="utf-8") as f:
            review = json.load(f)
    except (OSError, json.JSONDecodeError) as e:
        fail(f"리뷰 파일을 읽지 못했어요: {e}")

    body = review.get("body")
    comments = review.get("comments") or []
    if not isinstance(body, str) or not body.strip():
        fail("리뷰 본문이 비어 있어요.")
    if not isinstance(comments, list):
        fail("comments는 목록이어야 해요.")
    for c in comments:
        if not (isinstance(c, dict) and isinstance(c.get("path"), str)
                and isinstance(c.get("line"), int) and isinstance(c.get("body"), str)):
            fail(f"인라인 댓글 형식이 맞지 않아요: {c}")
        if not c["path"].strip() or UNSAFE_PATH.search(c["path"]):
            fail(f"인라인 댓글 경로가 올바르지 않아요: {c['path']!r}")

    texts = [body] + [c["body"] for c in comments]
    if any(BANNED.search(t) for t in texts):
        fail("AI 작성 표시가 들어 있어 게시하지 않아요.")
    # 422 재시도 때 줄 댓글은 경로와 함께 본문으로 옮겨지므로 경로도 예진 호칭 검사를 한다.
    # 경로는 파일 이름이라 AI 표시 검사는 하지 않는다(🤖.md 같은 파일로 리뷰가 막히지 않게).
    paths = [c["path"] for c in comments]
    if any(SELF_ADDRESS.search(t) for t in texts + paths):
        fail("리뷰가 예진을 부르고 있어 게시하지 않아요(작성자를 착각함).")

    # 승인 여부는 AI가 정한다. 단 P1이 있으면 승인하지 않는다(CONTRIBUTING 병합 기준).
    event = review.get("event")
    if event not in ("APPROVE", "REQUEST_CHANGES"):
        fail(f"event는 APPROVE나 REQUEST_CHANGES여야 해요: {event!r}")
    has_p1 = any((m := GRADE.match(c["body"])) and m.group(1) == "1" for c in comments)
    if event == "APPROVE" and has_p1:
        print("P1이 있어 APPROVE를 REQUEST_CHANGES로 바꿨어요.")
        event = "REQUEST_CHANGES"
    return event, body, comments


def main():
    repo = os.environ["REPO"]
    pr = os.environ["PR_NUMBER"]
    head = os.environ["HEAD_SHA"]
    event, body, comments = load_review(os.environ["REVIEW_FILE"])

    base = os.environ["BASE_REF"]
    code, out, err = gh(f"repos/{repo}/pulls/{pr}", "--jq", "[.head.sha, .state, .base.ref] | @tsv")
    if code != 0:
        fail(f"PR을 조회하지 못했어요: {err}")
    live_head, state, live_base = out.strip().split("\t")
    # 리뷰한 diff는 head와 base 둘 다로 정해진다. 둘 중 하나라도 바뀌었으면 올리지 않는다.
    if state != "open" or live_head != head or live_base != base:
        print(f"PR 상태가 바뀌어 게시하지 않아요(state={state}, head={live_head[:7]}, base={live_base}).")
        return

    payload = {
        "commit_id": head,
        "event": event,
        "body": body,
        "comments": [{**c, "side": "RIGHT"} for c in comments],
    }
    url = publish(repo, pr, head, payload)
    print(f"{REVIEWER} 리뷰 게시({event}): {url}")


def publish(repo, pr, head, payload):
    """리뷰를 올리고 링크를 돌려준다. 실패하면 중복 게시를 피해 한 번만 다시 시도한다."""
    url = f"repos/{repo}/pulls/{pr}/reviews"
    # 같은 커밋에 예전 요청으로 올린 리뷰와 구분하려고, 게시 시작 시각 뒤에 올라간 리뷰만 본다.
    since = datetime.datetime.now(datetime.timezone.utc).replace(microsecond=0).strftime("%Y-%m-%dT%H:%M:%SZ")
    code, out, err = gh("-X", "POST", url, "--input", "-", "--jq", ".html_url", payload=payload)
    if code == 0:
        return out.strip()

    if payload["comments"] and "HTTP 422" in err:
        # diff 밖 줄을 가리킨 댓글이 있으면 422가 나고 리뷰는 만들어지지 않는다. 인라인 댓글을 본문으로 옮겨 다시 올린다.
        print(f"줄 위치 오류로 인라인 댓글을 본문으로 옮겨 다시 올려요: {err.strip()}")
        moved = "\n".join(f"- `{c['path']}:{c['line']}` {c['body']}" for c in payload["comments"])
        payload = {**payload, "body": f"{payload['body']}\n\n**줄 댓글**\n{moved}", "comments": []}
        # 옮긴 최종 본문도 게시 전 검사를 한 번 더 한다.
        if BANNED.search(payload["body"]) or SELF_ADDRESS.search(payload["body"]):
            fail("본문으로 옮긴 리뷰가 게시 전 검사에 걸려 게시하지 않아요.")
        code, out, err = gh("-X", "POST", url, "--input", "-", "--jq", ".html_url", payload=payload)
        if code == 0:
            return out.strip()

    # 결과가 불명확한 오류(응답 유실 등)는 다시 올리지 않고, 같은 커밋에 이미 올라갔는지만 확인한다.
    # --paginate는 페이지마다 jq 결과를 한 줄씩 내므로 비어 있지 않은 마지막 줄을 쓴다.
    jq = f'[.[] | select(.user.login == "{REVIEWER}" and .commit_id == "{head}" and .submitted_at >= "{since}")] | last | .html_url // ""'
    code, out, _ = gh("--paginate", f"{url}?per_page=100", "--jq", jq)
    found = [line for line in out.splitlines() if line.strip()] if code == 0 else []
    if found:
        print(f"게시 응답은 실패였지만 리뷰가 이미 올라가 있어요: {found[-1]}")
        return found[-1]
    fail(f"리뷰를 게시하지 못했어요: {err}")


if __name__ == "__main__":
    main()
