import random
import unittest
from unittest.mock import patch

from data.build import generate
from data.check import Index, norm, verify
from data.schema import BIO, LABELS, LOCAL, SLOTS, load
from data.templates import FAMILIES, render
from eval.baseline import audit


class DataTests(unittest.TestCase):
    def test_matching(self):
        index = Index(["please delete my lab notes", "Ｄial Zynix!"])
        for text in ("please DELETE my lab-notes", "please delte my lab notes",
                     "my lab notes please delete", "dial zynix"):
            self.assertTrue(index.matches(text))
        self.assertFalse(index.matches("plan my day"))
        self.assertEqual(norm("Hello,  THERE!"), "hello there")

    def test_all_templates(self):
        rng = random.Random(7)
        slots = set()
        self.assertEqual(len(BIO), 17)
        for label in LABELS:
            for i in range(0 if label == "UNKNOWN" else -1, len(FAMILIES[label])):
                for style in ["plain", "voice", "typo", "casual", "short"]:
                    row = render(label, i, rng, style)
                    end = 0
                    for s in row["slots"]:
                        self.assertGreaterEqual(s["start"], end)
                        end = s["end"]
                        self.assertEqual(row["text"][s["start"]:end], s["value"])
                        slots.add(s["slot"])
        self.assertEqual(slots, set(SLOTS))

    def test_injected_leak(self):
        fake = dict(text="private phrase", family="train")
        with patch("data.check.load", return_value=[fake]), patch("data.check.protected", return_value=Index(["private phrase"])):
            with self.assertRaisesRegex(ValueError, "overlap"):
                verify()

    def test_baseline_fingerprint(self):
        self.assertTrue(audit()["consistent"])

    def test_review_generator(self):
        rows = list(generate("review", [], set()))
        self.assertEqual(len(rows), 100)
        self.assertTrue(all(r["slots"] for r in rows))

    def test_preview(self):
        if not (LOCAL / "train.jsonl").exists():
            self.skipTest("No local data build")
        self.assertEqual(len(load(LOCAL / "sample50.jsonl")), 50)
        self.assertTrue(verify(preview=True))
