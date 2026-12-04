#!/usr/bin/env python3
"""
Convert Markdown schedule plans (daily_plan_winter_sem_v2 format or simple table format)
into METIS timetable JSON.

Usage:
    python tools/md_to_schedule_json.py private/daily_plan.md -o private/schedule.json --pretty
"""

import argparse
import json
import re
import sys
import uuid

WEEKDAY_NAME_MAP = {
    1: "Monday",
    2: "Tuesday",
    3: "Wednesday",
    4: "Thursday",
    5: "Friday",
    6: "Saturday",
    7: "Sunday",
}

WEEKDAY_PARSE_MAP = {
    "mon": 1, "monday": 1, "somwar": 1, "somvaar": 1,
    "tue": 2, "tues": 2, "tuesday": 2, "mangalwar": 2, "mangalvaar": 2,
    "wed": 3, "wednesday": 3, "budhwar": 3, "budhvaar": 3,
    "thu": 4, "thur": 4, "thurs": 4, "thursday": 4, "guruwar": 4, "guruvaar": 4, "veervaar": 4,
    "fri": 5, "friday": 5, "shukrawar": 5, "shukravaar": 5,
    "sat": 6, "saturday": 6, "shaniwar": 6, "shanivaar": 6,
    "sun": 7, "sunday": 7, "ravivar": 7, "ravivaar": 7, "itwar": 7,
}

EMOJI_PATTERN = re.compile(
    "["
    "\U0001F600-\U0001F64F"  # emoticons
    "\U0001F300-\U0001F5FF"  # symbols & pictographs
    "\U0001F680-\U0001F6FF"  # transport & map
    "\U0001F1E0-\U0001F1FF"  # flags
    "\U0001F900-\U0001F9FF"  # supplemental symbols
    "\U0001FA00-\U0001FA6F"
    "\U0001FA70-\U0001FAFF"
    "\u2600-\u26FF"          # miscellaneous symbols
    "\u2700-\u27BF"          # dingbats
    "\uFE0F"                 # variation selector
    "]+",
    flags=re.UNICODE
)

def normalize_text(text: str) -> str:
    """Normalize dashes, strip bold/backticks/emoji, and collapse whitespace."""
    # En/em dashes and 'to' / '->' -> '-'
    t = text.replace("–", "-").replace("—", "-")
    t = re.sub(r"(?<=\d)\s*(?:to|->|→)\s*(?=\d)", " - ", t, flags=re.IGNORECASE)
    # Strip emojis
    t = EMOJI_PATTERN.sub("", t)
    # Strip bold (** or __), italics (* or _), backticks (`)
    t = re.sub(r"\*\*([^*]+)\*\*", r"\1", t)
    t = re.sub(r"`([^`]+)`", r"\1", t)
    t = re.sub(r"[*`]", "", t)
    # Collapse whitespace
    t = re.sub(r"\s+", " ", t).strip()
    return t

def parse_time_token(token: str, is_end: bool = False, prev_min: int | None = None, inherit_pm: bool = False) -> tuple[int, int]:
    """Parse single time token into (hour24, minute)."""
    clean = token.strip()
    match = re.match(r"^(\d{1,2}):(\d{2})(?:\s*([ap]m))?$", clean, re.IGNORECASE)
    if not match:
        raise ValueError(f"Invalid time token: {token}")
    h = int(match.group(1))
    m = int(match.group(2))
    ampm = match.group(3).lower() if match.group(3) else None

    if ampm == "pm":
        if h < 12:
            h += 12
    elif ampm == "am":
        if h == 12:
            h = 0
    else:
        # No explicit AM/PM
        if inherit_pm and h < 12:
            h += 12
        elif h in [1, 2, 3, 4, 5, 6]:
            h += 12
        elif h == 12:
            if is_end and prev_min is not None and prev_min >= 23 * 60:
                h = 24  # midnight boundary
        elif h in [7, 8, 9, 10, 11]:
            if prev_min is not None and prev_min >= 12 * 60:
                h += 12
    return h, m

def parse_time_range(range_str: str, prev_end_min: int | None = None) -> tuple[str, str, int, int]:
    """
    Parse a normalized time range string (e.g. '8:00 - 9:45', '2:00 - 5:35 PM', '5:35 - 11:20 PM', '11:40 - 12:00').
    Returns (start_str, end_str, start_min, end_min).
    """
    cleaned = range_str.replace("–", "-").replace("—", "-")
    cleaned = re.sub(r"\bto\b", "-", cleaned, flags=re.IGNORECASE)
    parts = cleaned.split("-", 1)
    if len(parts) != 2:
        raise ValueError(f"Invalid time range: {range_str}")
    start_raw = parts[0].strip()
    end_raw = parts[1].strip()

    # Check if end has PM
    end_has_pm = bool(re.search(r"\bpm\b", end_raw, re.IGNORECASE))
    start_has_ampm = bool(re.search(r"\b[ap]m\b", start_raw, re.IGNORECASE))

    # Inherit PM check for start
    inherit_pm = False
    if end_has_pm and not start_has_ampm:
        start_match = re.match(r"^(\d{1,2}):(\d{2})", start_raw)
        end_match = re.match(r"^(\d{1,2}):(\d{2})", end_raw)
        if start_match and end_match:
            sh = int(start_match.group(1))
            eh = int(end_match.group(1))
            eh_24 = eh + (12 if eh < 12 else 0)
            if sh < 12 and (sh + 12) * 60 + int(start_match.group(2)) <= eh_24 * 60 + int(end_match.group(2)):
                inherit_pm = True

    h1, m1 = parse_time_token(start_raw, is_end=False, prev_min=prev_end_min, inherit_pm=inherit_pm)
    start_min = h1 * 60 + m1

    h2, m2 = parse_time_token(end_raw, is_end=True, prev_min=start_min, inherit_pm=False)
    end_min = h2 * 60 + m2

    if end_min <= start_min:
        # If end seems earlier than start, check if end should be PM
        if h2 < 12 and (h2 + 12) * 60 + m2 > start_min:
            h2 += 12
            end_min = h2 * 60 + m2
        elif h2 == 12 and m2 == 0 and start_min >= 23 * 60:
            h2 = 24
            end_min = 1440

    if end_min <= start_min:
        raise ValueError(f"End time ({end_min}m) must be after start time ({start_min}m) in '{range_str}'")

    start_str = f"{h1:02d}:{m1:02d}"
    end_str = f"{h2:02d}:{m2:02d}"
    return start_str, end_str, start_min, end_min

def parse_markdown_schedule(md_content: str):
    """
    Parses Markdown schedules into timetable blocks and routine rules.
    Raises SystemExit(1) if 0 blocks or 0 rules are produced.
    """
    result, _ = parse_markdown_schedule_with_warnings(md_content)
    return result


def parse_markdown_schedule_with_warnings(md_content: str) -> tuple[dict, list[tuple[int, str]]]:
    """
    Parses Markdown schedules into timetable blocks, routine rules, and a list of
    (line_number, raw_line) for any unparsed schedule row or rule.
    """
    blocks = []
    rules = []
    weekday_evening_rules = []
    unparsed: list[tuple[int, str]] = []

    lines = md_content.splitlines()
    section = None  # "glance", "weekday_template", "tuesday", "saturday", "sunday", "rules", "other"
    prev_end_min = None
    matrix_afternoon_range = ("14:00", "17:35", 14 * 60, 17 * 60 + 35)

    for line_idx, line in enumerate(lines, start=1):
        raw_stripped = line.strip()
        if not raw_stripped:
            continue

        # Header detection
        header_match = re.match(r"^#{1,3}\s+(.+)$", raw_stripped)
        if header_match:
            prev_end_min = None
            header_text = normalize_text(header_match.group(1)).lower()
            if "timetable at a glance" in header_text:
                section = "glance"
            elif "weekday template" in header_text:
                section = "weekday_template"
            elif "tuesday" in header_text:
                section = "tuesday"
            elif "saturday" in header_text:
                section = "saturday"
            elif "sunday" in header_text:
                section = "sunday"
            elif "rule" in header_text:
                section = "rules"
            else:
                section = "other"
            continue

        # Numbered or bulleted prose rules under Rules section
        if section == "rules" and not raw_stripped.startswith("|"):
            if re.match(r"^(?:\d+[.)]|[-*])\s+", raw_stripped):
                parsed = parse_prose_rule_line(raw_stripped, rules)
                if not parsed:
                    print(f"WARN line {line_idx}: {raw_stripped}")
                    unparsed.append((line_idx, raw_stripped))
                continue

        # Table rows
        if raw_stripped.startswith("|"):
            if re.match(r"^\|(?:\s*:?-+:?\s*\|)+$", raw_stripped):
                # Markdown separator row (|---|---|)
                continue

            cells = [normalize_text(c) for c in raw_stripped.strip("|").split("|")]

            # Table Header rows
            if section == "glance" and any("day" in c.lower() for c in cells):
                # Try extracting afternoon range from column header (e.g. Afternoon (2:00 – 5:35 PM))
                for cell in cells:
                    time_match = re.search(r"(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*-\s*(\d{1,2}:\d{2}(?:\s*[ap]m)?)", cell, re.I)
                    if time_match:
                        try:
                            matrix_afternoon_range = parse_time_range(time_match.group(0))
                        except Exception:
                            pass
                continue

            if any(h in cells[0].lower() for h in ("time", "window", "day", "key", "block", "area")):
                continue

            # Section dispatch
            if section == "glance":
                parsed = parse_glance_row(cells, matrix_afternoon_range, blocks)
                if not parsed:
                    print(f"WARN line {line_idx}: {raw_stripped}")
                    unparsed.append((line_idx, raw_stripped))
                continue

            elif section in ("weekday_template", "tuesday", "saturday", "sunday"):
                parsed, prev_end_min = parse_template_row(
                    cells, section, line_idx, raw_stripped, prev_end_min,
                    rules, weekday_evening_rules
                )
                if not parsed:
                    print(f"WARN line {line_idx}: {raw_stripped}")
                    unparsed.append((line_idx, raw_stripped))
                continue

            elif section == "rules":
                parsed = parse_simple_rule_table_row(cells, rules)
                if not parsed:
                    print(f"WARN line {line_idx}: {raw_stripped}")
                    unparsed.append((line_idx, raw_stripped))
                continue

            else:
                # Any other table in the document
                print(f"WARN line {line_idx}: {raw_stripped}")
                unparsed.append((line_idx, raw_stripped))
                continue

    # Exit non-zero if 0 blocks or 0 rules produced
    if len(blocks) == 0 or len(rules) == 0:
        sys.stderr.write(f"Error: Produced {len(blocks)} blocks and {len(rules)} rules. Must produce > 0 of both.\n")
        sys.exit(1)

    return {
        "version": 1,
        "blocks": blocks,
        "rules": rules
    }, unparsed

def parse_glance_row(cells: list[str], afternoon_range: tuple, blocks: list) -> bool:
    if len(cells) < 2:
        return False
    day_str = cells[0].lower()
    
    # Check day
    weekdays = []
    if "sat/sun" in day_str or "weekend" in day_str:
        weekdays = [6, 7]
    else:
        for k, v in WEEKDAY_PARSE_MAP.items():
            if re.search(rf"\b{k}\b", day_str):
                weekdays = [v]
                break
    if not weekdays:
        return False

    # Morning column
    morning_cell = cells[1]
    if "free" not in morning_cell.lower() and morning_cell != "-":
        time_m = re.search(r"(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*-\s*(\d{1,2}:\d{2}(?:\s*[ap]m)?)", morning_cell, re.I)
        if time_m:
            try:
                s_str, e_str, s_min, e_min = parse_time_range(time_m.group(0))
                title = morning_cell[time_m.end():].strip().lstrip("·").strip()
                # Determine kind: if code ends in P/p -> LAB, else CLASS
                codes = re.findall(r"[a-zA-Z0-9]+", title)
                first_code = codes[0] if codes else ""
                kind = "LAB" if first_code.endswith(("P", "p")) else "CLASS"

                for d in weekdays:
                    blocks.append({
                        "id": str(uuid.uuid4()),
                        "weekday": d,
                        "start": s_str,
                        "end": e_str,
                        "title": title,
                        "kind": kind,
                        "fixed": True,
                        "tag": "lab" if kind == "LAB" else "theory"
                    })
            except Exception:
                return False

    # Afternoon column
    if len(cells) >= 3:
        afternoon_cell = cells[2]
        if "free" not in afternoon_cell.lower() and afternoon_cell != "-":
            s_str, e_str, _, _ = afternoon_range
            title = afternoon_cell.strip()
            for d in weekdays:
                blocks.append({
                    "id": str(uuid.uuid4()),
                    "weekday": d,
                    "start": s_str,
                    "end": e_str,
                    "title": title,
                    "kind": "CLASS",
                    "fixed": True,
                    "tag": "afternoon"
                })

    return True

def parse_template_row(cells: list[str], section: str, line_idx: int, raw_stripped: str,
                       prev_end_min: int | None, rules: list, weekday_evening_rules: list) -> tuple[bool, int | None]:
    if len(cells) < 2:
        return False, prev_end_min

    time_cell = cells[0]
    block_cell = cells[1]
    desc_cell = cells[2] if len(cells) > 2 else ""

    # Special case for Tuesday: "5:35 – 12:00 | Same as the weekday template"
    if section == "tuesday" and "same as the weekday template" in block_cell.lower():
        # Inherit evening rules from weekday template for Tuesday
        for r in weekday_evening_rules:
            rules.append({
                "id": str(uuid.uuid4()),
                "key": r["key"],
                "start": r["start"],
                "end": r["end"],
                "weekdays": [2],
                "hardness": r["hardness"],
                "note": r["note"]
            })
        return True, 24 * 60

    # Match time range
    time_m = re.search(r"(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*-\s*(\d{1,2}:\d{2}(?:\s*[ap]m)?)", time_cell, re.I)
    if not time_m:
        return False, prev_end_min

    try:
        s_str, e_str, s_min, e_min = parse_time_range(time_m.group(0), prev_end_min=prev_end_min)
    except Exception:
        return False, prev_end_min

    # Target weekdays by section
    if section == "weekday_template":
        weekdays = [1, 3, 4, 5]
    elif section == "tuesday":
        weekdays = [2]
    elif section == "saturday":
        weekdays = [6]
    elif section == "sunday":
        weekdays = [7]
    else:
        weekdays = [1, 2, 3, 4, 5]

    label_lower = block_cell.lower()
    rule_key = None
    hardness = "SOFT"

    # Routine rule matching:
    # rows whose block label contains GYM, library/DEEP WORK, Dinner + walk, Wake-up/sleep
    if "gym" in label_lower and "head to" not in label_lower:
        rule_key = "gym"
        hardness = "FIRM"
    elif "library" in label_lower or "deep work" in label_lower:
        rule_key = "library"
        hardness = "FIRM"
    elif "walk" in label_lower or "dinner" in label_lower:
        rule_key = "walk"
        hardness = "SOFT"
    elif "wake-up" in label_lower or "wakeup" in label_lower or "sleep" in label_lower or "wind-down" in label_lower:
        rule_key = "sleep"
        hardness = "FIRM"

    if rule_key:
        rule_obj = {
            "id": str(uuid.uuid4()),
            "key": rule_key,
            "start": s_str,
            "end": e_str,
            "weekdays": weekdays,
            "hardness": hardness,
            "note": desc_cell or None
        }
        rules.append(rule_obj)
        if section == "weekday_template" and s_min >= 17 * 60 + 35:
            weekday_evening_rules.append(rule_obj)
        return True, e_min

    return False, e_min

def parse_simple_rule_table_row(cells: list[str], rules: list) -> bool:
    if len(cells) < 2:
        return False
    key = cells[0].strip()
    window = cells[1].strip()
    time_m = re.search(r"(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*-\s*(\d{1,2}:\d{2}(?:\s*[ap]m)?)", window, re.I)
    if not time_m:
        return False
    try:
        s_str, e_str, _, _ = parse_time_range(time_m.group(0))
        weekdays = [1, 2, 3, 4, 5]
        hardness = "SOFT"
        note = None
        if len(cells) > 2 and cells[2]:
            weekdays = [WEEKDAY_PARSE_MAP.get(p.strip().lower(), 1) for p in cells[2].split(",") if p.strip().lower() in WEEKDAY_PARSE_MAP]
        if len(cells) > 3 and cells[3]:
            h_cand = cells[3].strip().upper()
            if h_cand in ("SOFT", "FIRM"):
                hardness = h_cand
        if len(cells) > 4 and cells[4]:
            note = cells[4].strip()
        rules.append({
            "id": str(uuid.uuid4()),
            "key": key,
            "start": s_str,
            "end": e_str,
            "weekdays": weekdays,
            "hardness": hardness,
            "note": note
        })
        return True
    except Exception:
        return False


def _pad_hour_token(tok: str) -> str:
    """Convert '7 PM' -> '7:00 PM' while leaving '7:30 PM' untouched."""
    m = re.match(r"^(\d{1,2})(\s*[ap]m)?$", tok.strip(), re.IGNORECASE)
    if m:
        return f"{m.group(1)}:00{m.group(2) or ''}"
    return tok.strip()


def parse_prose_rule_line(raw_line: str, rules: list) -> bool:
    """
    Parse a numbered or bulleted prose rule under a Rules section.
    Returns True if a valid RoutineRule with a time window was extracted, else False.
    """
    norm = normalize_text(raw_line)
    body = re.sub(r"^(?:\d+[.)]|[-*])\s+", "", norm).strip()
    if not body:
        return False

    # 1. Structured key: HH:MM - HH:MM (meta)
    struct_m = re.match(
        r"^([a-zA-Z0-9_-]+)\s*:\s*(\d{1,2}(?::\d{2})?(?:\s*[ap]m)?)\s*-\s*(\d{1,2}(?::\d{2})?(?:\s*[ap]m)?)(?:\s*\((.*?)\))?$",
        body,
        re.IGNORECASE,
    )
    if struct_m:
        key = struct_m.group(1).strip().lower()
        t1 = _pad_hour_token(struct_m.group(2))
        t2 = _pad_hour_token(struct_m.group(3))
        try:
            s_str, e_str, _, _ = parse_time_range(f"{t1} - {t2}")
        except Exception:
            return False
        meta_str = struct_m.group(4) or ""
        weekdays = [1, 2, 3, 4, 5]
        hardness = "SOFT"
        note = None
        for part in re.split(r",\s*(?=[a-zA-Z0-9_-]+\s*:)", meta_str):
            if ":" in part:
                k, v = [x.strip() for x in part.split(":", 1)]
                kl = k.lower()
                if "weekday" in kl:
                    days = [WEEKDAY_PARSE_MAP[t] for t in re.split(r"[,;\s]+", v.lower()) if t in WEEKDAY_PARSE_MAP]
                    if days:
                        weekdays = sorted(set(days))
                elif "hard" in kl and v.upper() in ("SOFT", "FIRM"):
                    hardness = v.upper()
                elif "note" in kl:
                    note = v
        rules.append({
            "id": str(uuid.uuid4()),
            "key": key,
            "start": s_str,
            "end": e_str,
            "weekdays": weekdays,
            "hardness": hardness,
            "note": note,
        })
        return True

    # 2. Natural prose rule with explicit time range (e.g. "from 5:45 PM until the 9:20 break" or "5:35 - 11:20 PM")
    lower = body.lower()
    range_m = re.search(
        r"(\d{1,2}(?::\d{2})?(?:\s*[ap]m)?)\s*(?:-|until(?:\s+the)?)\s*(\d{1,2}(?::\d{2})?(?:\s*[ap]m)?)",
        body,
        re.IGNORECASE,
    )
    if not range_m:
        return False

    t1 = _pad_hour_token(range_m.group(1))
    t2 = _pad_hour_token(range_m.group(2))
    # If start has PM and end has no AM/PM, inherit PM onto end
    if re.search(r"\bpm\b", t1, re.I) and not re.search(r"\b[ap]m\b", t2, re.I):
        t2 = f"{t2} PM"
    try:
        s_str, e_str, _, _ = parse_time_range(f"{t1} - {t2}")
    except Exception:
        return False

    if "gym" in lower or "workout" in lower:
        key = "gym"
    elif "library" in lower or "deep work" in lower or "phone in your bag" in lower:
        key = "library"
    elif "walk" in lower or "dinner" in lower:
        key = "walk"
    elif "sleep" in lower or "wind-down" in lower or "wake-up" in lower:
        key = "sleep"
    else:
        return False

    found_days = sorted({v for k, v in WEEKDAY_PARSE_MAP.items() if re.search(rf"\b{k}\b", lower)})
    if "weekend" in lower or "sat/sun" in lower:
        weekdays = sorted(set(found_days) | {6, 7})
    elif found_days:
        weekdays = found_days
    else:
        weekdays = [1, 2, 3, 4, 5]

    hardness = "FIRM" if ("firm" in lower or "non-negotiable" in lower or key in ("gym", "library", "sleep")) else "SOFT"
    rules.append({
        "id": str(uuid.uuid4()),
        "key": key,
        "start": s_str,
        "end": e_str,
        "weekdays": weekdays,
        "hardness": hardness,
        "note": body,
    })
    return True

def print_summary(result: dict):
    print("\n" + "=" * 55)
    print("           METIS TIMETABLE SUMMARY")
    print("=" * 55)
    blocks_by_day = {d: [] for d in range(1, 8)}
    for b in result["blocks"]:
        blocks_by_day[b["weekday"]].append(b)

    for d in range(1, 8):
        day_name = WEEKDAY_NAME_MAP[d]
        d_blocks = sorted(blocks_by_day[d], key=lambda x: x["start"])
        # Find matching rules for this day
        d_rules = [r for r in result["rules"] if d in r.get("weekdays", [])]
        d_rules = sorted(d_rules, key=lambda x: x["start"])

        print(f"\n📅 {day_name} (Weekday {d}): {len(d_blocks)} block(s), {len(d_rules)} rule(s)")
        if d_blocks:
            print("  Blocks:")
            for b in d_blocks:
                fixed_str = "fixed" if b.get("fixed") else "flexible"
                print(f"    • {b['start']} – {b['end']}: {b['title']} [{b['kind']}, {fixed_str}]")
        else:
            print("  Blocks: None (Free)")

        if d_rules:
            print("  Rules:")
            for r in d_rules:
                print(f"    • {r['key']}: {r['start']} – {r['end']} [{r['hardness']}]")
        else:
            print("  Rules: None")

    print("\n" + "=" * 55)
    print(f"Total Blocks: {len(result['blocks'])}")
    print(f"Total Rules : {len(result['rules'])}")
    print("=" * 55 + "\n")

def main():
    parser = argparse.ArgumentParser(description="Convert Markdown timetable to JSON schema.")
    parser.add_argument("input_pos", nargs="?", help="Path to input Markdown file")
    parser.add_argument("-i", "--input", dest="input_flag", help="Path to input Markdown file")
    parser.add_argument("-o", "--output", help="Path to output JSON file (default: stdout)")
    parser.add_argument("--pretty", action="store_true", help="Pretty print JSON")
    args = parser.parse_args()

    input_path = args.input_flag or args.input_pos
    if not input_path:
        parser.error("Input file must be specified via positional argument or -i/--input.")

    try:
        with open(input_path, "r", encoding="utf-8") as f:
            content = f.read()
    except Exception as e:
        sys.stderr.write(f"Error reading {input_path}: {e}\n")
        sys.exit(1)

    result, unparsed = parse_markdown_schedule_with_warnings(content)

    print_summary(result)

    indent = 2 if args.pretty else None
    json_str = json.dumps(result, indent=indent)

    if args.output:
        try:
            with open(args.output, "w", encoding="utf-8") as f:
                f.write(json_str + "\n")
            print(f"Successfully converted {len(result['blocks'])} blocks and {len(result['rules'])} rules to {args.output}")
        except Exception as e:
            sys.stderr.write(f"Error writing to {args.output}: {e}\n")
            sys.exit(1)
    else:
        sys.stdout.write(json_str + "\n")

    if unparsed:
        sys.stderr.write(f"Error: {len(unparsed)} unparsed schedule/rule line(s) encountered.\n")
        sys.exit(2)

if __name__ == "__main__":
    main()
