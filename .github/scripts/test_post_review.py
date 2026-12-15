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

    def test_p1_comment_makes_request_changes_even_if_ai_says_approve(self):
        event, _, _ = self.load({"event": "APPROVE", "body": "본문",
                                 "comments": [{"path": "a.py", "line": 1, "body": "P1 · 문제"}]})
        self.assertEqual(event, "REQUEST_CHANGES")

    def test_no_p1_makes_approve_even_if_ai_says_request_changes(self):
        event, _, _ = self.load({"event": "REQUEST_CHANGES", "body": "본문",
                                 "comments": [{"path": "a.py", "line": 1, "body": "P2 · 의견"}]})
        self.assertEqual(event, "APPROVE")

    def test_ai_mark_is_rejected(self):
        with self.assertRaises(SystemExit):
            self.load({"body": "좋아요\n\nGenerated with Claude Code", "comments": []})

    def test_empty_body_is_rejected(self):
        with self.assertRaises(SystemExit):
            self.load({"body": " ", "comments": []})

    def test_comment_without_line_is_rejected(self):
        with self.assertRaises(SystemExit):
            self.load({"body": "본문", "comments": [{"path": "a.py", "body": "P3 · 의견"}]})


if __name__ == "__main__":
    unittest.main()
