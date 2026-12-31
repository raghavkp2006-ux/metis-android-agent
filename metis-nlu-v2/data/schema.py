import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOCAL = ROOT / "local"
OLD = ROOT.parent / "ml/nlu_v1"
ASSET = ROOT.parent / "app/src/main/assets/nlu_intent_model.json"
LABELS = json.loads(ASSET.read_text(encoding="utf8"))["classes"]
assert len(LABELS) == len(set(LABELS)) == 21
SLOTS = "task new_name time date duration person message priority".split()
BIO = ["O"] + [f"{p}-{s}" for s in SLOTS for p in "BI"]
STRICT = set("COMPLETE_TASK DELETE_TASK POSTPONE_TASK RENAME_TASK PRIORITIZE_TASK".split())
READ = set("CHECK_CALENDAR CHECK_TASKS CHECK_MEMORY PERSON_COMMITMENTS PLAN_DAY PROJECT_STATUS WHAT_SHOULD_I_DO".split())


def tier(label):
    if label in STRICT:
        return "strict"
    return "read" if label in READ and label != "CHECK_MEMORY" else "write"


def save(path, rows):
    path.write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in rows), encoding="utf8")


def load(path):
    return [json.loads(line) for line in path.read_text(encoding="utf8").splitlines()]
