import random
import unittest
from unittest.mock import patch

from collections import Counter
from data.build import draft, scale_inventory
from data.annotations import audit, skeleton, decode
from data.grouping import components
from data.patterns import BANK, TITLES
from data.privacy import substitute
from data.check import Index, norm, verify
from data.schema import BIO, LABELS, LOCAL, SLOTS, load
from data.templates import FAMILIES, render
from eval.baseline import audit as baseline_audit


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
        self.assertTrue(baseline_audit()["consistent"])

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
        previous = LOCAL / "previous_sample.jsonl"
        exclude = {norm(r["text"]) for r in load(previous)} if previous.exists() else set()
        self.assertEqual(sample, random.Random(314159).sample(
            [r for r in rows if norm(r["text"]) not in exclude], 100))
        self.assertFalse(exclude & {norm(r["text"]) for r in sample})
        self.assertEqual(sum(r["language"]=="hinglish" for r in rows),700)
        for label in LABELS:
            group = [r for r in rows if r["intent"]==label]
            self.assertEqual(sum(r["language"]=="hinglish" for r in group),40 if label=="UNKNOWN" else 33)
        for r in rows:
            audit(r)
            self.assertNotIn('""',r["text"])
        self.assertGreater(sum(r["source"]=="Qwen3" for r in rows),445)
        self.assertTrue(any(r["source"]=="data.csv" for r in load(LOCAL / "dev.jsonl")))
        self.assertTrue(all(r["language"]!="unmarked" for r in load(LOCAL / "eligible.jsonl")))
        self.assertEqual(len(rows), 2000)
        self.assertEqual(len({norm(r["text"]) for r in rows}), 2000)
        self.assertEqual(set(r["intent"] for r in rows), set(LABELS))
        self.assertLessEqual(max(Counter(skeleton(r) for r in rows).values()), 30)
        self.assertFalse((LOCAL / "ready").exists())
        self.assertTrue(verify(preview=True))

    def test_legacy_coverage(self):
        r = {"source": "data.csv", "reference": 1}
        scale_inventory([r],[r])
        for wrong in ([], [r,r]):
            with self.assertRaises(ValueError):
                scale_inventory([r],wrong)

    def test_cross_source_grouping(self):
        rows = [dict(text=t, slots=decode(t,"p1"), source=src)
                for t,src in [("call Zynix", "PRESTO"), ("call Plonix", "Qwen3")]]
        self.assertEqual(len(components(rows)),1)
        self.assertEqual(rows[0]["family"],rows[1]["family"])

    def test_incomplete_slots(self):
        with self.assertRaises(ValueError):
            audit(dict(text="delete the entry", slots=[], intent="DELETE_TASK", language="english"))
