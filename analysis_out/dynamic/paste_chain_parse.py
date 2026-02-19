#!/usr/bin/env python3
import json
import sys
from pathlib import Path


def load_events(path: Path):
    events = []
    for line in path.read_text(encoding="utf-8", errors="ignore").splitlines():
        line = line.strip()
        if not line.startswith("{") or '"tag"' not in line:
            continue
        try:
            events.append(json.loads(line))
        except Exception:
            continue
    return events


def main():
    if len(sys.argv) != 2:
        print("usage: paste_chain_parse.py <frida_log.txt>")
        return 1

    p = Path(sys.argv[1])
    if not p.exists():
        print(f"file not found: {p}")
        return 2

    ev = load_events(p)
    print(f"events={len(ev)}")

    keys = {
        "dc_paste_json",
        "M_4e4be8_entry_like",
        "M_4e4e2c_cb1_like",
        "M_4e50fc_cb2_like",
        "M_4e576c_final_like",
        "text_inject_direct",
        "wv_eval_probe",
        "lambda_onReceiveValue",
        "app_log_probe",
    }

    for i, e in enumerate(ev):
        tag = e.get("tag", "")
        if tag not in keys:
            continue
        ts = e.get("ts", "")
        print(f"[{i:05d}] {ts} {tag} {json.dumps(e, ensure_ascii=False)}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
