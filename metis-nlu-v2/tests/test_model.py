import unittest

import torch
from transformers import BertConfig, BertModel

from data.schema import BIO, LABELS
from eval.score import metrics, passes
from train.calibrate import classify, tune
from train.model import Joint, align, decode


class ModelTests(unittest.TestCase):
    def test_roundtrip(self):
        offsets = [(0, 0), (0, 4), (5, 7), (7, 10), (0, 0)]
        tags = align(offsets, [dict(slot="person", start=5, end=10)])
        self.assertEqual(tags, [-100, 0, BIO.index("B-person"), BIO.index("I-person"), -100])
        self.assertEqual(decode(offsets, [max(t, 0) for t in tags]), [["person", 5, 10]])
        self.assertEqual(align(offsets, None), [-100]*5)
        with self.assertRaises(ValueError):
            align(offsets, [dict(slot="person", start=5, end=12)])

    def test_backprop(self):
        encoder = BertModel(BertConfig(vocab_size=32, hidden_size=16, num_hidden_layers=1,
                                       num_attention_heads=2, intermediate_size=32))
        net = Joint(encoder)
        x = torch.ones((2, 7), dtype=torch.long)
        y, z = net(x, x)
        self.assertEqual(y.shape, (2, 21))
        self.assertEqual(z.shape, (2, 7, 17))
        (y.sum()+z.sum()).backward()
        self.assertIsNotNone(encoder.embeddings.word_embeddings.weight.grad)

    def test_calibration(self):
        logits = torch.eye(len(LABELS))
        cal = tune(logits, torch.arange(len(LABELS)))
        t = cal["thresholds"]
        self.assertLess(t["read"], t["write"])
        self.assertLess(t["write"], t["strict"])
        self.assertEqual(classify(logits, cal)[0], LABELS)

    def test_gate(self):
        rows = [dict(text="don't", intent="UNKNOWN", language="english", style="vague", slots=None)]
        good = metrics(rows, ["UNKNOWN"])
        bad = metrics(rows, ["DELETE_TASK"])
        self.assertEqual(bad["destructive"], 1)
        self.assertFalse(passes({}))
        self.assertFalse(passes({"a": dict(joint=bad, tfidf=good)}))
        self.assertFalse(passes({"a": dict(joint=good, tfidf=good)}))
        self.assertTrue(passes({"a": dict(joint=good, tfidf=bad)}))
