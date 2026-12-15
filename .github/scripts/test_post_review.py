"""post_review.py의 리뷰 JSON 검사 테스트. 실행: python3 -m unittest discover -s .github/scripts"""

import json
import os
import tempfile
import unittest

import post_review


class LoadReviewTest(unittest.TestCase):
    def load(self, review):
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as f:
            json.dump(review, f, ensure_ascii=False)
        self.addCleanup(os.unlink, f.name)
        return post_review.load_review(f.name)

    def test_ai_approve_is_kept(self):
        event, _, _ = self.load({"event": "APPROVE", "body": "본문",
                                 "comments": [{"path": "a.py", "line": 1, "body": "P2 · 의견"}]})
        self.assertEqual(event, "APPROVE")

    def test_p1_blocks_ai_approve(self):
        event, _, _ = self.load({"event": "APPROVE", "body": "본문",
                                 "comments": [{"path": "a.py", "line": 1, "body": "P1 · 문제"}]})
        self.assertEqual(event, "REQUEST_CHANGES")

    def test_ai_request_changes_is_kept_without_p1(self):
        event, _, _ = self.load({"event": "REQUEST_CHANGES", "body": "본문",
                                 "comments": [{"path": "a.py", "line": 1, "body": "P2 · 의견"}]})
        self.assertEqual(event, "REQUEST_CHANGES")

    def test_ai_request_changes_is_kept(self):
        event, _, _ = self.load({"event": "REQUEST_CHANGES", "body": "본문",
                                 "comments": [{"path": "a.py", "line": 1, "body": "P1 · 문제"}]})
        self.assertEqual(event, "REQUEST_CHANGES")

    def test_unknown_event_is_rejected(self):
        with self.assertRaises(SystemExit):
            self.load({"event": "COMMENT", "body": "본문", "comments": []})

    def test_ai_mark_is_rejected(self):
        with self.assertRaises(SystemExit):
            self.load({"event": "APPROVE", "body": "좋아요\n\nGenerated with Claude Code", "comments": []})

    def test_empty_body_is_rejected(self):
        with self.assertRaises(SystemExit):
            self.load({"event": "APPROVE", "body": " ", "comments": []})

    def test_comment_without_line_is_rejected(self):
        with self.assertRaises(SystemExit):
            self.load({"event": "APPROVE", "body": "본문", "comments": [{"path": "a.py", "body": "P3 · 의견"}]})


if __name__ == "__main__":
    unittest.main()
