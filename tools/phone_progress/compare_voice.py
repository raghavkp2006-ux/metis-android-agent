"""Compare the rendered .test conversations with the same scripts on main."""
import argparse
import html
import json
from pathlib import Path


def load(path):
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines()]


def cell(text):
    return html.escape(text, quote=False).replace("|", "&#124;").replace("\n", "<br>")


def compare(before, after):
    if {row["case"] for row in after} != set(range(1, 21)):
        raise ValueError("Expected 20 phone conversations")
    report = [
        "# 20 chat conversations on the phone",
        "",
        "Both runs used the isolated dev.metis.agent.phone.test app. The probe submitted each turn to the "
        "activity’s request model and read the displayed reply from Compose. Each numbered conversation "
        "started with a fresh chat. Follow-ups stayed in that chat.",
        "",
        "Mira is a test profile with three open tasks, two timetable blocks today and a three-day streak. "
        "The choices shown below fill an editable draft. The existing proposal cards still require explicit "
        "acceptance. No proposal was accepted. Card details are omitted from this comparison.",
        "",
        "## Greetings and local context",
    ]
    headings = {8: "Unavailable and unclear requests", 13: "Negations", 15: "Actions and follow-ups"}
    for old, new in zip(before, after, strict=True):
        case = new["case"]
        if any(old[k] != new[k] for k in ("case", "input", "status", "actions")) or new["status"] == "FAILED":
            raise ValueError(f"Routing changed or failed in conversation {case}")
        if case <= 14 and new["actions"]:
            raise ValueError(f"Unexpected proposal in conversation {case}")
        if case <= 14 and not 2 <= len(new["options"]) <= 3:
            raise ValueError(f"Expected two or three choices in conversation {case}")
        if case in headings:
            report += ["", "## " + headings.pop(case)]
        if report[-1].startswith("## "):
            report += ["", "| # | You | Before | After |", "| --- | --- | --- | --- |"]
        options = " · ".join("**" + cell(o) + "**" for o in new["options"])
        choices = "<br><br>" + options if options else ""
        report.append(f'| {case} | {cell(new["input"])} | {cell(old["reply"])} | {cell(new["reply"])}{choices} |')
    return "\n".join(report) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.write_text(compare(load(args.before), load(args.after)), encoding="utf-8", newline="\n")
