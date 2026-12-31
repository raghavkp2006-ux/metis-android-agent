import json
import unittest
from collections import Counter, defaultdict

from data.annotations import audit
from data.build import scale_inventory
from data.check import norm, protected, verify
from data.localization import checks, RESERVED
from data.schema import LABELS, LOCAL, load
from data.scale import (OUT, shape, template_key, inventory,
                        validate_scale, clock, DIGITAL, DEV_WORD, LEGACY)
from data.sources import collect


class ScaleTests(unittest.TestCase):
    def test_shape_masks_values(self):
        def key(t):
            return shape(dict(intent="UNKNOWN", text=t, slots=[]))
        self.assertEqual(key("don't call Priya"), key("Don't call Amma!"))
        self.assertEqual(key("leave laundry alone"), key("leave groceries alone"))
        self.assertEqual(key("don't set an alarm for 8:15 pm"), key("don't set an alarm for 9 am"))
        self.assertEqual(template_key("please add V"), template_key("add J"))
        self.assertNotEqual(template_key("call P"), template_key("give P a call"))

    def test_dayparts(self):
        for text, expected in [("raat 5:45 pm", "shaam paune 6 baje"),
                               ("shaam 11:30 pm", "raat saade 11 baje"),
                               ("subah 7 am baje", "subah 7 baje")]:
            self.assertEqual(DIGITAL.sub(clock,text),expected)

    def test_inventory(self):
        groups = inventory()
        self.assertEqual(len(groups), 42)
        for forms in groups.values():
            new = {template_key(k) for k,v in forms.items() if v[0]=="expansion"}
            self.assertGreaterEqual(len(new), 8)

    @unittest.skipUnless((OUT/"report.json").exists(), "Build the scaled corpus first")
    def test_saved_corpus(self):
        report = json.loads((OUT/"report.json").read_text())
        train,dev = [load(OUT/f"{split}.jsonl") for split in ("train","dev")]
        rows = train+dev
        for key,value in validate_scale(train,dev).items():
            self.assertEqual(value,report[key])
        self.assertEqual(checks(train,dev),report["localization"])
        self.assertFalse(any(DEV_WORD.search(r["text"]) for r in train))
        self.assertEqual(set(RESERVED),{n for r in dev for n in DEV_WORD.findall(r["text"])})
        self.assertEqual({r["intent"] for r in rows if r["source"]=="expansion"},set(LABELS))
        pilot = load(LOCAL/"pilot.jsonl")
        self.assertLessEqual({norm(r["text"]) for r in pilot},{norm(r["text"]) for r in rows})
        self.assertGreaterEqual(len(set(map(shape,rows))-set(map(shape,pilot))),400)
        for r in rows:
            if r["slots"] is not None:
                audit(r)
            else:
                self.assertIn(r["source"], LEGACY)
        scale_inventory(list(collect(protected(),defaultdict(Counter))),rows)
        self.assertEqual(verify(directory=OUT),report["sha256"])
        self.assertFalse((LOCAL/"ready").exists())
        self.assertFalse(report["training_authorized"])
