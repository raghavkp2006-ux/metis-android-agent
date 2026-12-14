#!/usr/bin/env python3
"""
Unit tests for tools/md_to_schedule_json.py using an anonymized daily_plan fixture.
"""

import io
import os
import sys
import tempfile
import unittest
from contextlib import redirect_stdout, redirect_stderr

# Add tools/ to path
sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
import md_to_schedule_json as converter

ANONYMIZED_FIXTURE = """# 🚀 Anonymized Semester Plan, v2 (7:00 AM → 12:00 AM)

> Built around your **Winter Sem timetable** and your rules:
> 🏋️ **Gym before 12 noon** · 📚 **Library straight after class (5:35 → 11:20 PM) on weekdays** · 🚶 **Walk at ~7 PM with your meal break** · 🌙 **No night library on Sat/Sun**

---

## 🔍 Your timetable at a glance

| Day | Morning | Afternoon (2:00 – 5:35 PM) |
|---|---|---|
| **Mon** | 8:00 – 9:45 · CS101A (theory) | CS201L · CS202L · CS203L · CS204L |
| **Tue** | ✅ **Completely free** | CS204L · CS101A · CS205L · CS206P |
| **Wed** | 8:00 – 9:40 · CS207P (lab) | CS206P · CS201L · CS202L · CS203L |
| **Thu** | 8:00 – 9:40 · CS208P (lab) | CS203L · CS204L · CS101A · CS205L |
| **Fri** | 8:00 – 9:40 · CS209P (lab) | CS205L · CS206P · CS201L · CS202L |
| **Sat/Sun** | Free | Free |

---

## 📅 Weekday template (Mon, Wed, Thu, Fri)

| Time | Block | What to do |
|---|---|---|
| **7:00 – 7:30** | 🌅 Wake-up | Morning water and stretch. |
| **7:30 – 7:50** | 🍳 Breakfast | Oats and fruit. |
| **8:00 – 9:45** | 🎓 Class / Lab | Scheduled morning slot. |
| **9:45 – 10:00** | 🚶 Head to gym + change | Walk over to gym. |
| **10:00 – 11:10** | 🏋️ **GYM (70 min)** | Daily lift and core. |
| **11:10 – 11:40** | 🚿 Shower + change | Quick shower. |
| **11:40 – 12:40** | 🟢 **Vibecoding** (60 min) | Build session. |
| **12:40 – 1:25** | 🍛 Lunch | Post-workout meal. |
| **1:25 – 1:50** | 😴 Nap / reset | 20 min nap. |
| **2:00 – 5:35** | 🎓 **Afternoon classes** | Back-to-back lectures. |
| **5:35 – 5:45** | 📚 Straight to library | Walk to library, phone in bag. |
| **5:45 – 7:00** | 🔴 **DEEP WORK 1: DSA** (75 min) | Algorithms practice. |
| **7:00 – 7:50** | 🍽️ **Dinner + walk** | Evening meal and stroll. |
| **7:50 – 9:20** | 🔴 **DEEP WORK 2** (90 min) | Hands-on projects. |
| **9:20 – 9:35** | ☕ Break | Water and stretch. |
| **9:35 – 10:35** | 🔴 **DEEP WORK 3: DSA round 2** (60 min) | Problem solving. |
| **10:35 – 11:05** | 🟠 Light block | Code review and reading. |
| **11:05 – 11:20** | 📝 Daily review | Next day planning. |
| **11:20 – 11:40** | 🚶 Back to room | Head back. |
| **11:40 – 12:00** | 🌙 Wind-down | Sleep by midnight. |

---

## 📅 Tuesday (free-morning, builder day)

| Time | Block | What to do |
|---|---|---|
| **7:00 – 8:15** | 🌅 Wake-up + breakfast | Calm start. |
| **8:30 – 9:40** | 🏋️ **GYM (70 min)** | Morning training session. |
| **9:40 – 10:20** | 🚿 Shower + change | Refresh. |
| **10:20 – 12:40** | 🟢 **Vibecoding / ML project** (2 h 20 min) | Big build window. |
| **12:40 – 1:25** | 🍛 Lunch | Nutrition. |
| **1:25 – 1:50** | 😴 Nap / reset | Power nap. |
| **2:00 – 5:35** | 🎓 Classes | Afternoon block. |
| **5:35 – 12:00** | Same as the weekday template | Evening library rotation. |

---

## 📅 Saturday (no night library)

| Time | Block | What to do |
|---|---|---|
| **7:30 – 8:30** | 🌅 Wake-up + breakfast | Relaxed morning. |
| **9:00 – 10:10** | 🏋️ **GYM** | Weekend lift. |
| **10:10 – 10:40** | 🚿 Shower + change | Change. |
| **10:40 – 1:00** | 🟢 **Project day** (2 h 20 min) | Deep engineering. |
| **1:00 – 2:00** | 🍛 Lunch + rest | Break. |
| **2:00 – 2:30** | 😴 Reset | Rest. |
| **2:30 – 5:30** | 🔴 **DSA** (3 h with a 10 min break) | Weekly marathon. |
| **5:30 – 7:00** | 🌤️ Free time | Errands. |
| **7:00 – 7:50** | 🍽️ Dinner + walk | Food and fresh air. |
| **7:50 onward** | 🌙 **Night off** | Friends and relaxation. |

---

## 📅 Sunday (no night library)

| Time | Block | What to do |
|---|---|---|
| **8:00 – 9:00** | 🌅 Wake-up + breakfast | Easy start. |
| **9:00 – 10:10** | 🏋️ **GYM or active rest** | Mobility. |
| **10:30 – 12:30** | 🟠 Mock test / LeetCode contest | Timed contest. |
| **12:30 – 2:00** | 🍛 Lunch + rest | Food. |
| **2:00 – 2:30** | 😴 Reset | Nap. |
| **2:30 – 4:00** | 🔴 **Weekly review + DSA** | Retrospective. |
| **4:00 – 5:30** | 🎓 **College catch-up** | Preparation. |
| **5:30 – 7:00** | 🌤️ Free time | Down time. |
| **7:00 – 7:50** | 🍽️ Dinner + walk | Meal. |
| **8:00 – 8:45** | 📝 Plan the week | Goal setting. |
| **8:45 – 10:30** | 🌙 Free | Rest. |
| **10:30 – 11:00** | 🛌 Wind-down | Asleep early. |
"""

class TestMdToScheduleJson(unittest.TestCase):

    def test_dash_bold_emoji_normalization(self):
        raw = "🏋️ **GYM (70 min)** — 5:35 – 11:20 PM `code`"
        norm = converter.normalize_text(raw)
        self.assertNotIn("🏋️", norm)
        self.assertNotIn("**", norm)
        self.assertNotIn("`", norm)
        self.assertNotIn("—", norm)
        self.assertNotIn("–", norm)
        self.assertIn("GYM (70 min)", norm)
        self.assertIn("5:35 - 11:20 PM", norm)

    def test_am_pm_inheritance(self):
        # 5:35 - 11:20 PM -> 17:35 to 23:20
        s, e, sm, em = converter.parse_time_range("5:35 – 11:20 PM")
        self.assertEqual(s, "17:35")
        self.assertEqual(e, "23:20")
        self.assertEqual(sm, 17 * 60 + 35)
        self.assertEqual(em, 23 * 60 + 20)

        # 2:00 - 5:35 PM -> 14:00 to 17:35
        s, e, sm, em = converter.parse_time_range("2:00 – 5:35 PM")
        self.assertEqual(s, "14:00")
        self.assertEqual(e, "17:35")

        # 9:45 - 10:00 (morning) -> 09:45 to 10:00
        s, e, sm, em = converter.parse_time_range("9:45 – 10:00")
        self.assertEqual(s, "09:45")
        self.assertEqual(e, "10:00")

        # 12:40 - 1:25 (afternoon) -> 12:40 to 13:25
        s, e, sm, em = converter.parse_time_range("12:40 – 1:25")
        self.assertEqual(s, "12:40")
        self.assertEqual(e, "13:25")

        # 11:40 - 12:00 (late night wind-down, prev_min=1400) -> 23:40 to 24:00
        s, e, sm, em = converter.parse_time_range("11:40 – 12:00", prev_end_min=1400)
        self.assertEqual(s, "23:40")
        self.assertEqual(e, "24:00")
        self.assertEqual(em, 1440)

        # 10:30 - 11:00 (late night wind-down, prev_min=1300) -> 22:30 to 23:00
        s, e, sm, em = converter.parse_time_range("10:30 – 11:00", prev_end_min=1300)
        self.assertEqual(s, "22:30")
        self.assertEqual(e, "23:00")

    def test_free_tuesday_morning(self):
        with redirect_stdout(io.StringIO()):
            result = converter.parse_markdown_schedule(ANONYMIZED_FIXTURE)
        tue_fixed = [b for b in result["blocks"] if b["weekday"] == 2 and b["fixed"]]
        # Tuesday has NO fixed morning block, only 1 fixed afternoon block
        self.assertEqual(len(tue_fixed), 1)
        self.assertEqual(tue_fixed[0]["start"], "14:00")
        self.assertEqual(tue_fixed[0]["end"], "17:35")
        self.assertEqual(tue_fixed[0]["kind"], "CLASS")
        self.assertTrue(tue_fixed[0]["fixed"])

        # Tuesday also has flexible ROUTINE activity blocks (e.g. project, meal, break, transition)
        tue_flex = [b for b in result["blocks"] if b["weekday"] == 2 and not b["fixed"]]
        self.assertGreater(len(tue_flex), 0)
        self.assertTrue(all(b["kind"] == "ROUTINE" for b in tue_flex))

        # Tuesday has routine rules inherited from weekday evening + Tuesday morning
        tue_rules = [r for r in result["rules"] if 2 in r["weekdays"]]
        tue_keys = {r["key"] for r in tue_rules}
        self.assertIn("gym", tue_keys)
        self.assertIn("library", tue_keys)
        self.assertIn("walk", tue_keys)
        self.assertIn("sleep", tue_keys)

    def test_sat_sun_no_blocks_and_rules(self):
        with redirect_stdout(io.StringIO()):
            result = converter.parse_markdown_schedule(ANONYMIZED_FIXTURE)
        sat_fixed = [b for b in result["blocks"] if b["weekday"] == 6 and b["fixed"]]
        sun_fixed = [b for b in result["blocks"] if b["weekday"] == 7 and b["fixed"]]
        self.assertEqual(len(sat_fixed), 0)
        self.assertEqual(len(sun_fixed), 0)

        # Weekend activity blocks (dsa, project, study, review, meal, break) are preserved as flexible ROUTINE
        sat_tags = {b["tag"] for b in result["blocks"] if b["weekday"] == 6}
        sun_tags = {b["tag"] for b in result["blocks"] if b["weekday"] == 7}
        self.assertTrue({"project", "dsa", "meal", "break", "transition"}.issubset(sat_tags))
        self.assertTrue({"study", "dsa", "review", "meal", "break"}.issubset(sun_tags))

        sat_rules = [r for r in result["rules"] if 6 in r["weekdays"]]
        sat_keys = {r["key"] for r in sat_rules}
        self.assertIn("sleep", sat_keys)
        self.assertIn("gym", sat_keys)
        self.assertIn("walk", sat_keys)

        sun_rules = [r for r in result["rules"] if 7 in r["weekdays"]]
        sun_keys = {r["key"] for r in sun_rules}
        self.assertIn("sleep", sun_keys)
        self.assertIn("gym", sun_keys)
        self.assertIn("walk", sun_keys)

    def test_ignored_vs_failed_on_fixture(self):
        result, ignored, failed, conflicts = converter.parse_markdown_schedule_detailed(ANONYMIZED_FIXTURE)
        self.assertEqual(failed, [])
        self.assertEqual(conflicts, [])
        self.assertGreater(len(ignored), 0)
        # Straight to library (17:35-17:45) must be a transition block, not a library rule
        transitions = [b for b in result["blocks"] if b.get("tag") == "transition" and b["start"] == "17:35"]
        self.assertGreater(len(transitions), 0)
        lib_1735 = [r for r in result["rules"] if r["key"] == "library" and r["start"] == "17:35"]
        self.assertEqual(lib_1735, [])

    def test_non_zero_exit_on_empty_output(self):
        empty_md = "# Empty\n\nNo tables here.\n"
        with self.assertRaises(SystemExit) as cm:
            with redirect_stdout(io.StringIO()), redirect_stderr(io.StringIO()):
                converter.parse_markdown_schedule(empty_md)
        self.assertNotEqual(cm.exception.code, 0)

    def test_timetable_importer_validation_rules(self):
        """
        Validates the generated JSON against the exact rules checked by TimetableImporter.kt:
        1. No overlapping fixed blocks on the same weekday.
        2. endMin > startMin, startMin in 0..1439, endMin in 1..1440.
        3. weekday in 1..7.
        4. kind in CLASS, LAB, ROUTINE, FREE.
        5. Rule hardness in SOFT, FIRM.
        """
        with redirect_stdout(io.StringIO()):
            result = converter.parse_markdown_schedule(ANONYMIZED_FIXTURE)
        blocks = result["blocks"]
        rules = result["rules"]

        self.assertGreater(len(blocks), 9)
        self.assertEqual(len([b for b in blocks if b["fixed"]]), 9)
        self.assertGreaterEqual(len(rules), 10)

        # Validate blocks
        for b in blocks:
            self.assertIn(b["weekday"], range(1, 8))
            s_min = int(b["start"].split(":")[0]) * 60 + int(b["start"].split(":")[1])
            e_min = int(b["end"].split(":")[0]) * 60 + int(b["end"].split(":")[1])
            self.assertGreater(e_min, s_min)
            self.assertIn(s_min, range(0, 1440))
            self.assertIn(e_min, range(1, 1441))
            self.assertIn(b["kind"], ("CLASS", "LAB", "ROUTINE", "FREE"))
            self.assertTrue(len(b["title"].strip()) > 0)

        # Validate no overlaps among fixed blocks on the same weekday
        by_day = {}
        for b in blocks:
            if b.get("fixed", True):
                by_day.setdefault(b["weekday"], []).append(b)

        for day, day_blocks in by_day.items():
            sorted_b = sorted(day_blocks, key=lambda x: x["start"])
            for i in range(len(sorted_b) - 1):
                b1 = sorted_b[i]
                b2 = sorted_b[i + 1]
                e1 = int(b1["end"].split(":")[0]) * 60 + int(b1["end"].split(":")[1])
                s2 = int(b2["start"].split(":")[0]) * 60 + int(b2["start"].split(":")[1])
                self.assertLessEqual(e1, s2, f"Overlap on day {day}: {b1['title']} and {b2['title']}")

        # Validate rules
        for r in rules:
            self.assertTrue(len(r["key"].strip()) > 0)
            self.assertIn(r["hardness"], ("SOFT", "FIRM"))
            s_min = int(r["start"].split(":")[0]) * 60 + int(r["start"].split(":")[1])
            e_min = int(r["end"].split(":")[0]) * 60 + int(r["end"].split(":")[1])
            self.assertGreater(e_min, s_min)
            self.assertIn(s_min, range(0, 1440))
            self.assertIn(e_min, range(1, 1441))
            for wd in r["weekdays"]:
                self.assertIn(wd, range(1, 8))

    def test_numbered_prose_rules_and_walk_firm(self):
        md = """## 🔍 Your timetable at a glance

| Day | Morning | Afternoon (2:00 – 5:35 PM) |
|---|---|---|
| **Mon** | 8:00 – 9:45 · CS101A (theory) | CS201L |

## 📅 Weekday template (Mon, Wed, Thu, Fri)

| Time | Block | What to do |
|---|---|---|
| **7:00 – 7:50 PM** | 🍽️ Dinner + walk | Evening stroll |

## 🛡️ Rules that make or break this

1. **Phone in your bag, on silent, from 5:45 PM until the 9:20 break.** Library focus window.
2. **Your 7 PM walk is non-negotiable.**
3. **gym: 10:00 - 11:10 AM (weekdays: Mon, Wed, Fri, hardness: FIRM, note: Morning lift)**
4. **Never skip lunch or dinner to gain time.**
"""
        result, ignored, failed, conflicts = converter.parse_markdown_schedule_detailed(md)
        self.assertEqual(failed, [])
        self.assertEqual(conflicts, [])
        rules = result["rules"]
        # Rule 1 (phone-silence advice) must NOT create a duplicate/overlapping library rule;
        # Rule 2 upgrades walk to FIRM; Rule 3 parses structured gym rule; Rule 4 is IGNORED.
        self.assertEqual(len(rules), 2)
        walk_rule = next(r for r in rules if r["key"] == "walk")
        self.assertEqual(walk_rule["hardness"], "FIRM")
        gym_rule = next(r for r in rules if r["key"] == "gym")
        self.assertEqual(gym_rule["start"], "10:00")
        self.assertEqual(gym_rule["end"], "11:10")
        self.assertEqual(gym_rule["weekdays"], [1, 3, 5])
        self.assertTrue(any("Never skip lunch" in txt for _, txt in ignored))

    def test_non_zero_exit_on_failed_row(self):
        md = """## 🔍 Your timetable at a glance

| Day | Morning | Afternoon (2:00 – 5:35 PM) |
|---|---|---|
| **Mon** | 8:00 – 9:45 · CS101A (theory) | CS201L |

## 📅 Weekday template (Mon, Wed, Thu, Fri)

| Time | Block | What to do |
|---|---|---|
| **10:00 – 11:10** | 🏋️ **GYM** | Lift |
| **bad-time** | ❓ Unknown activity | Mystery |
"""
        with tempfile.TemporaryDirectory() as tmpdir:
            in_path = os.path.join(tmpdir, "plan.md")
            out_path = os.path.join(tmpdir, "out.json")
            with open(in_path, "w", encoding="utf-8") as f:
                f.write(md)
            old_argv = sys.argv
            sys.argv = ["md_to_schedule_json.py", in_path, "-o", out_path]
            stdout_buf = io.StringIO()
            stderr_buf = io.StringIO()
            try:
                with self.assertRaises(SystemExit) as cm:
                    with redirect_stdout(stdout_buf), redirect_stderr(stderr_buf):
                        converter.main()
                self.assertNotEqual(cm.exception.code, 0)
            finally:
                sys.argv = old_argv
            self.assertIn("FAILED line", stdout_buf.getvalue())
            self.assertIn("Unknown activity", stdout_buf.getvalue())
            self.assertIn("FAILED line(s)", stderr_buf.getvalue())

    def test_overlap_conflict_detected(self):
        md = """## 🔍 Your timetable at a glance

| Day | Morning | Afternoon (2:00 – 5:35 PM) |
|---|---|---|
| **Mon** | 8:00 – 9:45 · CS101A (theory) | CS201L |

## 📅 Weekday template (Mon, Wed, Thu, Fri)

| Time | Block | What to do |
|---|---|---|
| **9:00 – 10:10** | 🏋️ **GYM** | Overlaps Monday 8:00-9:45 class |
"""
        result, _, failed, conflicts = converter.parse_markdown_schedule_detailed(md)
        self.assertEqual(failed, [])
        self.assertGreater(len(conflicts), 0)
        self.assertTrue(any("Monday" in c and "overlaps" in c for c in conflicts))

        with tempfile.TemporaryDirectory() as tmpdir:
            in_path = os.path.join(tmpdir, "plan.md")
            out_path = os.path.join(tmpdir, "out.json")
            with open(in_path, "w", encoding="utf-8") as f:
                f.write(md)
            old_argv = sys.argv
            sys.argv = ["md_to_schedule_json.py", in_path, "-o", out_path]
            stdout_buf = io.StringIO()
            stderr_buf = io.StringIO()
            try:
                with self.assertRaises(SystemExit) as cm:
                    with redirect_stdout(stdout_buf), redirect_stderr(stderr_buf):
                        converter.main()
                self.assertNotEqual(cm.exception.code, 0)
            finally:
                sys.argv = old_argv
            self.assertIn("CONFLICT on Monday", stdout_buf.getvalue())
            self.assertIn("overlap conflict", stderr_buf.getvalue())

if __name__ == "__main__":
    unittest.main()
