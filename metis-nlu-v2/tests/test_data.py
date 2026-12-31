import random
import unittest
from unittest.mock import patch

from collections import Counter
from data.build import draft
from data.patterns import BANK, TITLES
from data.privacy import substitute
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
        rows = list(draft(Index([])))
        self.assertEqual(len(rows), 100)
        self.assertTrue(all(r["slots"] for r in rows))

    def test_inventory(self):
        self.assertEqual(set(BANK), set(LABELS))
        for patterns in BANK.values():
            self.assertGreaterEqual(len(set(map(norm, patterns))), 100)
        self.assertGreaterEqual(len(set(TITLES)), 500)

    def test_redaction(self):
        masked = substitute("call Placeholder now", [1], 2026)
        self.assertNotIn("Placeholder", masked)
        self.assertRegex(masked, r"^call [A-Za-z]+ now$")

    def test_pilot(self):
        if not (LOCAL / "pilot.jsonl").exists():
            self.skipTest("No local pilot")
        rows = load(LOCAL / "pilot.jsonl")
        sample = load(LOCAL / "sample100.jsonl")
        self.assertEqual(sample, random.Random(2026).sample(rows, 100))
        self.assertEqual(len(rows), 2000)
        self.assertEqual(len({norm(r["text"]) for r in rows}), 2000)
        self.assertEqual(set(r["intent"] for r in rows), set(LABELS))
        self.assertLessEqual(max(Counter(r["family"] for r in rows).values()), 30)
        self.assertFalse((LOCAL / "ready").exists())
        self.assertTrue(verify(preview=True))
