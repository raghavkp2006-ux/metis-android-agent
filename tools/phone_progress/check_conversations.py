"""Check the isolated phone transcript against the v1 fixtures, using the phone's local day."""
import argparse
import csv
from datetime import date, timedelta
from pathlib import Path


def expected(today):
    tomorrow = today + timedelta(days=1)
    monday = today + timedelta(days=(-today.weekday()) % 7)
    friday = today + timedelta(days=(4 - today.weekday()) % 7)
    sunday = today + timedelta(days=6 - today.weekday())
    next_monday = today + timedelta(days=7 - today.weekday())
    return {
        0: f"remind drink water {today}T16:00 null null",
        1: f"remind pay the fee {tomorrow}T21:00 null null",
        2: f"remind the lab record {today}T21:00 null null",
        3: f"remind charge my laptop {today}T20:00 null null",
        4: f"remind paani peene {today}T17:00 null null",
        5: f"remind fees bharne {tomorrow}T21:00 null null",
        6: f"remind laundry {today}T21:00 null null",
        7: f"remind submit form {today}T18:00 null null",
        8: f"remind the quiz {tomorrow}T21:00 null null",
        9: f"remind pack my bag {today}T21:00 null null",
        10: f"postpone lab report {monday}T21:00",
        11: f"postpone DSP assignment {tomorrow}T21:00",
        12: f"postpone gym {today}T21:00",
        13: f"postpone reading {next_monday}T21:00",
        14: f"postpone lab report {tomorrow}T21:00",
        15: f"postpone assignment {monday}T21:00",
        16: f"postpone gym {today}T21:00",
        17: f"postpone quiz prep {friday}T21:00",
        18: f"postpone laundry {sunday}T21:00",
        19: f"postpone poster {today + timedelta(days=2)}T21:00",
        35: f"remind call Priya {tomorrow}T21:00 Priya Priya",
        36: f"postpone reading {friday}T20:00",
        39: f"remind call Sam {tomorrow}T07:15 Sam Sam",
        40: f"postpone quiz {tomorrow}T08:30",
    }


def check(path, today):
    cases = {i: [] for i in range(45)}
    with path.open(encoding="utf-8", newline="") as source:
        for turn in csv.DictReader(source, delimiter="\t"):
            cases[int(turn["case"])].append(turn)
    targets = expected(today)
    for i, turns in cases.items():
        if not turns or any(t["status"] == "FAILED" for t in turns):
            raise ValueError(f"Missing or failed case {i}")
        for j, turn in enumerate(turns):
            target = targets.get(i, "") if j == len(turns) - 1 else ""
            if (turn["actions"] or "") != target or (turn["status"] == "PROPOSAL") != bool(target):
                raise ValueError(f"Case {i}, turn {j}: expected {target!r}, got {turn}")
        if i in targets:
            questions = ["AM or PM?"]
            if i not in (0, 2, 3, 4, 7, 36, 39):
                questions.insert(0, "What time?")
            if i == 13:
                questions.insert(0, "Which date?")
            if [t["message"] for t in turns[:-1]] != questions:
                raise ValueError(f"Wrong questions in case {i}")
    print(f"{sum(map(len, cases.values()))} turns, {len(targets)} exact proposals, "
          f"{len(cases) - len(targets)} controls without proposals")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("transcript", type=Path)
    parser.add_argument("phone_date", type=date.fromisoformat)
    args = parser.parse_args()
    check(args.transcript, args.phone_date)
