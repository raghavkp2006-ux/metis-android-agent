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
    "\U0001F7E0-\U0001F7EF"  # colored circles/squares
    "\U0001FA00-\U0001FA6F"
    "\U0001FA70-\U0001FAFF"
    "\u2600-\u26FF"          # miscellaneous symbols
    "\u2700-\u27BF"          # dingbats
    "\uFE0F"                 # variation selector
    "]+",
    flags=re.UNICODE,
)


def normalize_text(text: str) -> str:
    """Normalize dashes, strip bold/backticks/emoji, and collapse whitespace."""
    t = text.replace("–", "-").replace("—", "-")
    t = re.sub(r"(?<=\d)\s*(?:to|->|→)\s*(?=\d)", " - ", t, flags=re.IGNORECASE)
    t = EMOJI_PATTERN.sub("", t)
    t = re.sub(r"\*\*([^*]+)\*\*", r"\1", t)
    t = re.sub(r"`([^`]+)`", r"\1", t)
    t = re.sub(r"[*`]", "", t)
    t = re.sub(r"\s+", " ", t).strip()
    return t


def _to_minutes(hhmm: str) -> int:
    h, m = map(int, hhmm.split(":"))
    return h * 60 + m


def parse_time_token(
    token: str, is_end: bool = False, prev_min: int | None = None, inherit_pm: bool = False
) -> tuple[int, int]:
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
        if inherit_pm and h < 12:
            h += 12
        elif h in [1, 2, 3, 4, 5, 6]:
            h += 12
        elif h == 12:
            if is_end and prev_min is not None and prev_min >= 23 * 60:
                h = 24
        elif h in [7, 8, 9, 10, 11]:
            if prev_min is not None and prev_min >= 12 * 60:
                h += 12
    return h, m


def parse_time_range(range_str: str, prev_end_min: int | None = None) -> tuple[str, str, int, int]:
    """
    Parse a normalized time range string (e.g. '8:00 - 9:45', '2:00 - 5:35 PM', '11:40 - 12:00').
    Returns (start_str, end_str, start_min, end_min).
    """
    cleaned = range_str.replace("–", "-").replace("—", "-")
    cleaned = re.sub(r"\bto\b", "-", cleaned, flags=re.IGNORECASE)
    parts = cleaned.split("-", 1)
    if len(parts) != 2:
        raise ValueError(f"Invalid time range: {range_str}")
    start_raw = parts[0].strip()
    end_raw = parts[1].strip()

    end_has_pm = bool(re.search(r"\bpm\b", end_raw, re.IGNORECASE))
    start_has_ampm = bool(re.search(r"\b[ap]m\b", start_raw, re.IGNORECASE))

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
        if h2 < 12 and (h2 + 12) * 60 + m2 > start_min:
            h2 += 12
            end_min = h2 * 60 + m2
        elif h2 == 12 and m2 == 0 and start_min >= 23 * 60:
            h2 = 24
            end_min = 1440

    if end_min <= start_min:
        raise ValueError(f"End time ({end_min}m) must be after start time ({start_min}m) in '{range_str}'")

    return f"{h1:02d}:{m1:02d}", f"{h2:02d}:{m2:02d}", start_min, end_min


def check_overlaps(blocks: list[dict], rules: list[dict]) -> list[str]:
    """
    Check for time overlaps per weekday across all blocks and all rules.
    Returns a list of human-readable conflict descriptions.
    """
    conflicts: list[str] = []
    for day in range(1, 8):
        day_name = WEEKDAY_NAME_MAP[day]
        entries: list[tuple[int, int, str]] = []
        for b in blocks:
            if b["weekday"] == day:
                entries.append((
                    _to_minutes(b["start"]),
                    _to_minutes(b["end"]),
                    f"block '{b['title']}' ({b['start']}-{b['end']})",
                ))
        for r in rules:
            if day in r.get("weekdays", []):
                entries.append((
                    _to_minutes(r["start"]),
                    _to_minutes(r["end"]),
                    f"rule '{r['key']}' ({r['start']}-{r['end']})",
                ))
        entries.sort(key=lambda x: (x[0], x[1]))
        for i in range(len(entries)):
            s1, e1, label1 = entries[i]
            for j in range(i + 1, len(entries)):
                s2, e2, label2 = entries[j]
                if s2 < e1:
                    conflicts.append(f"CONFLICT on {day_name}: {label1} overlaps {label2}")
                else:
                    break
    return conflicts


def parse_markdown_schedule(md_content: str) -> dict:
    """
    Parses Markdown schedules into timetable blocks and routine rules.
    Raises SystemExit(1) if 0 blocks or 0 rules are produced.
    """
    result, _, _, _ = parse_markdown_schedule_detailed(md_content)
    return result


def parse_markdown_schedule_detailed(
    md_content: str,
) -> tuple[dict, list[tuple[int, str]], list[tuple[int, str]], list[str]]:
    """
    Parses Markdown schedules into:
      - result dict {"version": 1, "blocks": [...], "rules": [...]}
      - ignored: list of (line_idx, raw_line) intentionally skipped (headings, summary tables, advice without times, etc.)
      - failed: list of (line_idx, raw_line) schedule rows or timed rules that failed to parse
      - conflicts: list of overlap conflict strings across blocks and rules
    """
    blocks: list[dict] = []
    rules: list[dict] = []
    weekday_evening_rules: list[dict] = []
    weekday_evening_blocks: list[dict] = []
    ignored: list[tuple[int, str]] = []
    failed: list[tuple[int, str]] = []
    walk_firm_from_prose = False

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
            ignored.append((line_idx, raw_stripped))
            continue

        # Numbered or bulleted prose rules under Rules section
        if section == "rules" and not raw_stripped.startswith("|"):
            if re.match(r"^(?:\d+[.)]|[-*])\s+", raw_stripped):
                norm_rule = normalize_text(raw_stripped).lower()
                if "walk" in norm_rule and "non-negotiable" in norm_rule:
                    walk_firm_from_prose = True
                status = parse_prose_rule_line(raw_stripped, rules)
                if status == "ignored":
                    ignored.append((line_idx, raw_stripped))
                elif status == "failed":
                    failed.append((line_idx, raw_stripped))
                continue

        # Table rows
        if raw_stripped.startswith("|"):
            if re.match(r"^\|(?:\s*:?-+:?\s*\|)+$", raw_stripped):
                continue

            cells = [normalize_text(c) for c in raw_stripped.strip("|").split("|")]

            if section == "glance" and any("day" in c.lower() for c in cells):
                for cell in cells:
                    time_match = re.search(
                        r"(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*-\s*(\d{1,2}:\d{2}(?:\s*[ap]m)?)",
                        cell,
                        re.I,
                    )
                    if time_match:
                        try:
                            matrix_afternoon_range = parse_time_range(time_match.group(0))
                        except Exception:
                            pass
                ignored.append((line_idx, raw_stripped))
                continue

            if cells[0].lower() in ("time", "window", "day", "key", "block", "area"):
                ignored.append((line_idx, raw_stripped))
                continue

            if section == "glance":
                if not parse_glance_row(cells, matrix_afternoon_range, blocks):
                    failed.append((line_idx, raw_stripped))
                continue

            elif section in ("weekday_template", "tuesday", "saturday", "sunday"):
                status, prev_end_min = parse_template_row(
                    cells, section, prev_end_min,
                    blocks, rules, weekday_evening_blocks, weekday_evening_rules,
                )
                if status == "ignored":
                    ignored.append((line_idx, raw_stripped))
                elif status == "failed":
                    failed.append((line_idx, raw_stripped))
                continue

            elif section == "rules":
                if not parse_simple_rule_table_row(cells, rules):
                    failed.append((line_idx, raw_stripped))
                continue

            else:
                ignored.append((line_idx, raw_stripped))
                continue

    if walk_firm_from_prose:
        for r in rules:
            if r["key"] == "walk":
                r["hardness"] = "FIRM"

    if len(blocks) == 0 or len(rules) == 0:
        sys.stderr.write(f"Error: Produced {len(blocks)} blocks and {len(rules)} rules. Must produce > 0 of both.\n")
        sys.exit(1)

    conflicts = check_overlaps(blocks, rules)
    return {"version": 1, "blocks": blocks, "rules": rules}, ignored, failed, conflicts


def parse_glance_row(cells: list[str], afternoon_range: tuple, blocks: list) -> bool:
    if len(cells) < 2:
        return False
    day_str = cells[0].lower()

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

    morning_cell = cells[1]
    if "free" not in morning_cell.lower() and morning_cell != "-":
        time_m = re.search(r"(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*-\s*(\d{1,2}:\d{2}(?:\s*[ap]m)?)", morning_cell, re.I)
        if not time_m:
            return False
        try:
            s_str, e_str, _, _ = parse_time_range(time_m.group(0))
            title = morning_cell[time_m.end():].strip().lstrip("·").strip()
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
                    "tag": "lab" if kind == "LAB" else "theory",
                })
        except Exception:
            return False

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
                    "tag": "afternoon",
                })

    return True


def _classify_activity_tag(label_lower: str) -> str | None:
    """Map non-rule template row labels to one of the supported ledger tags."""
    if "straight to library" in label_lower or "head to gym" in label_lower or "shower" in label_lower or "back to room" in label_lower:
        return "transition"
    if "dsa" in label_lower:
        return "dsa"
    if "vibecoding" in label_lower or "project" in label_lower:
        return "project"
    if "daily review" in label_lower or "plan the week" in label_lower or "review" in label_lower:
        return "review"
    if "breakfast" in label_lower or "lunch" in label_lower or "dinner" in label_lower:
        return "meal"
    if "light block" in label_lower or "mock test" in label_lower or "leetcode" in label_lower or "college catch-up" in label_lower or "study" in label_lower:
        return "study"
    if "nap" in label_lower or "reset" in label_lower or "break" in label_lower or "free" in label_lower or "night off" in label_lower:
        return "break"
    return None


def parse_template_row(
    cells: list[str],
    section: str,
    prev_end_min: int | None,
    blocks: list,
    rules: list,
    weekday_evening_blocks: list,
    weekday_evening_rules: list,
) -> tuple[str, int | None]:
    """Return ('parsed'|'ignored'|'failed', next_prev_end_min)."""
    if len(cells) < 2:
        return "failed", prev_end_min

    time_cell = cells[0]
    block_cell = cells[1]
    desc_cell = cells[2] if len(cells) > 2 else ""
    label_lower = block_cell.lower()

    # Special case for Tuesday: "5:35 – 12:00 | Same as the weekday template"
    if section == "tuesday" and "same as the weekday template" in label_lower:
        for r in weekday_evening_rules:
            rules.append({
                "id": str(uuid.uuid4()),
                "key": r["key"],
                "start": r["start"],
                "end": r["end"],
                "weekdays": [2],
                "hardness": r["hardness"],
                "note": r["note"],
            })
        for b in weekday_evening_blocks:
            blocks.append({
                "id": str(uuid.uuid4()),
                "weekday": 2,
                "start": b["start"],
                "end": b["end"],
                "title": b["title"],
                "kind": b["kind"],
                "fixed": b["fixed"],
                "tag": b["tag"],
            })
        return "parsed", 24 * 60

    # Parse time range or "<time> onward"
    onward_m = re.match(r"^(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s+onward$", time_cell, re.I)
    if onward_m:
        try:
            h1, m1 = parse_time_token(onward_m.group(1), is_end=False, prev_min=prev_end_min)
            s_min, e_min = h1 * 60 + m1, 24 * 60
            if e_min <= s_min:
                return "failed", prev_end_min
            s_str, e_str = f"{h1:02d}:{m1:02d}", "24:00"
        except Exception:
            return "failed", prev_end_min
    else:
        time_m = re.search(r"(\d{1,2}:\d{2}(?:\s*[ap]m)?)\s*-\s*(\d{1,2}:\d{2}(?:\s*[ap]m)?)", time_cell, re.I)
        if not time_m:
            return "failed", prev_end_min
        try:
            s_str, e_str, s_min, e_min = parse_time_range(time_m.group(0), prev_end_min=prev_end_min)
        except Exception:
            return "failed", prev_end_min

    # Ignore matrix class/lab duplicates in template tables
    if re.fullmatch(r"(?:class\s*/\s*lab|afternoon classes|classes)", label_lower):
        return "ignored", e_min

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

    # 1. Routine rules (gym, library, walk, sleep)
    rule_key = None
    hardness = "SOFT"
    if "gym" in label_lower and "head to" not in label_lower:
        rule_key = "gym"
        hardness = "FIRM"
    elif ("library" in label_lower or "deep work" in label_lower) and "straight to library" not in label_lower:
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
            "note": desc_cell or None,
        }
        rules.append(rule_obj)
        if section == "weekday_template" and s_min >= 17 * 60 + 35:
            weekday_evening_rules.append(rule_obj)
        return "parsed", e_min

    # 2. Activity blocks (kind="ROUTINE", fixed=False, specific tag)
    tag = _classify_activity_tag(label_lower)
    if tag:
        for d in weekdays:
            b_obj = {
                "id": str(uuid.uuid4()),
                "weekday": d,
                "start": s_str,
                "end": e_str,
                "title": block_cell,
                "kind": "ROUTINE",
                "fixed": False,
                "tag": tag,
            }
            blocks.append(b_obj)
            if section == "weekday_template" and d == 1 and s_min >= 17 * 60 + 35:
                weekday_evening_blocks.append(b_obj)
        return "parsed", e_min

    return "failed", e_min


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
            parsed_days = [
                WEEKDAY_PARSE_MAP[p.strip().lower()]
                for p in cells[2].split(",")
                if p.strip().lower() in WEEKDAY_PARSE_MAP
            ]
            if parsed_days:
                weekdays = sorted(set(parsed_days))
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
            "note": note,
        })
        return True
    except Exception:
        return False


def _pad_hour_token(tok: str) -> str:
    m = re.match(r"^(\d{1,2})(\s*[ap]m)?$", tok.strip(), re.IGNORECASE)
    if m:
        return f"{m.group(1)}:00{m.group(2) or ''}"
    return tok.strip()


def parse_prose_rule_line(raw_line: str, rules: list) -> str:
    """
    Parse a numbered or bulleted prose rule under a Rules section.
    Returns 'parsed', 'ignored' (advice with no time range), or 'failed' (timed rule that failed).
    """
    norm = normalize_text(raw_line)
    body = re.sub(r"^(?:\d+[.)]|[-*])\s+", "", norm).strip()
    if not body:
        return "ignored"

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
            return "failed"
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
        return "parsed"

    # 2. Prose rule without a time range (e.g., phone advice, 7 PM walk non-negotiable, meal advice) -> ignored
    range_m = re.search(
        r"(\d{1,2}(?::\d{2})?(?:\s*[ap]m)?)\s*(?:-|until(?:\s+the)?)\s*(\d{1,2}(?::\d{2})?(?:\s*[ap]m)?)",
        body,
        re.IGNORECASE,
    )
    if not range_m:
        return "ignored"

    # Phone-silence advice spanning the existing library/walk evening should not duplicate or overlap walk
    lower = body.lower()
    if "phone in your bag" in lower:
        return "ignored"

    t1 = _pad_hour_token(range_m.group(1))
    t2 = _pad_hour_token(range_m.group(2))
    if re.search(r"\bpm\b", t1, re.I) and not re.search(r"\b[ap]m\b", t2, re.I):
        t2 = f"{t2} PM"
    try:
        s_str, e_str, _, _ = parse_time_range(f"{t1} - {t2}")
    except Exception:
        return "failed"

    if "gym" in lower or "workout" in lower:
        key = "gym"
    elif "library" in lower or "deep work" in lower:
        key = "library"
    elif "walk" in lower or "dinner" in lower:
        key = "walk"
    elif "sleep" in lower or "wind-down" in lower or "wake-up" in lower:
        key = "sleep"
    else:
        return "failed"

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
    return "parsed"


def print_summary(result: dict):
    print("\n" + "=" * 65)
    print("                METIS TIMETABLE SUMMARY (ALL ENTRIES)")
    print("=" * 65)

    for d in range(1, 8):
        day_name = WEEKDAY_NAME_MAP[d]
        entries = []
        for b in result["blocks"]:
            if b["weekday"] == d:
                entries.append((
                    b["start"], b["end"], "BLOCK", b["title"],
                    b["kind"], "fixed" if b.get("fixed") else "flex", b.get("tag") or "-",
                ))
        for r in result["rules"]:
            if d in r.get("weekdays", []):
                entries.append((
                    r["start"], r["end"], "RULE", r["key"],
                    r["hardness"], "-", "-",
                ))
        entries.sort(key=lambda x: (x[0], x[1]))

        print(f"\n📅 {day_name} (Weekday {d}): {len(entries)} entries")
        if entries:
            print("  | Start | End   | Type  | Kind/Hard | Fixed | Tag        | Title / Key |")
            print("  |-------|-------|-------|-----------|-------|------------|-------------|")
            for s, e, etype, title, kind_hard, fixed_str, tag in entries:
                print(f"  | {s} | {e} | {etype:<5} | {kind_hard:<9} | {fixed_str:<5} | {tag:<10} | {title} |")
        else:
            print("  (None)")

    print("\n" + "=" * 65)
    print(f"Total Blocks: {len(result['blocks'])}")
    print(f"Total Rules : {len(result['rules'])}")
    print("=" * 65 + "\n")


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

    result, ignored, failed, conflicts = parse_markdown_schedule_detailed(content)

    for ln, txt in ignored:
        print(f"IGNORED line {ln}: {txt}")
    for ln, txt in failed:
        print(f"FAILED line {ln}: {txt}")
    for c in conflicts:
        print(c)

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

    if failed or conflicts:
        sys.stderr.write(
            f"Error: {len(failed)} FAILED line(s) and {len(conflicts)} overlap conflict(s) encountered.\n"
        )
        sys.exit(2)


if __name__ == "__main__":
    main()
