#!/usr/bin/env python3
"""Analyse rapide des CSV du banc Sonic Sphere v0.30.

Usage : python3 scripts/analysis_v030.py [docs/measurements/v030]
Lecture seule ; n'écrit aucun fichier. JVM desktop, pas de mesure appareil.
"""
import csv
import sys
from collections import defaultdict
from pathlib import Path


def num(value):
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def stats(rows, key):
    vals = [num(r.get(key)) for r in rows]
    vals = [v for v in vals if v is not None]
    if not vals:
        return "n/a"
    return f"min {min(vals):.3f} / moy {sum(vals)/len(vals):.3f} / max {max(vals):.3f} (n={len(vals)})"


def main(folder):
    d = Path(folder)
    for name in ("stability_v030.csv", "ab_versions_v030.csv", "modes_v030.csv",
                 "reverb_ab_v030.csv", "presets_v030.csv", "tail_v030.csv",
                 "performance_v030.csv"):
        path = d / name
        if not path.exists():
            print(f"[absent] {name}")
            continue
        rows = list(csv.DictReader(path.open(encoding="utf-8")))
        print(f"\n== {name} : {len(rows)} lignes")
        if name == "ab_versions_v030.csv":
            groups = defaultdict(list)
            for r in rows:
                groups[r["config"]].append(r)
            for cfg, rs in groups.items():
                print(f"  {cfg}: az_max {stats(rs, 'az_max')}; rev_off_pct "
                      f"{stats(rs, 'rev_off_pct')}; hard_clip total "
                      f"{sum(int(num(r['hard_clip']) or 0) for r in rs)}; GR {stats(rs, 'limiter_gr_max_db')}")
        elif name == "modes_v030.csv":
            groups = defaultdict(list)
            for r in rows:
                groups[r["style"]].append(r)
            for style, rs in groups.items():
                print(f"  {style}: az_max {stats(rs, 'az_max')}; side {stats(rs, 'mean_side_db')}; "
                      f"rev_off {stats(rs, 'rev_off_pct')}; GR {stats(rs, 'limiter_gr_max_db')}")
        elif name == "stability_v030.csv":
            groups = defaultdict(list)
            for r in rows:
                groups[r["version"]].append(r)
            for ver, rs in groups.items():
                print(f"  {ver}: hard_clip {sum(int(num(r['hard_clip_samples']) or 0) for r in rs)}; "
                      f"peak {stats(rs, 'max_peak')}; veto {stats(rs, 'veto_pct')}; "
                      f"GR {stats(rs, 'limiter_gr_max_db')}; usable {stats(rs, 'usable_pct')}")
        elif name == "reverb_ab_v030.csv":
            for r in rows:
                print(f"  {r['item']} {r['room']}: dRMS {r['delta_rms_vs_on_db']} dB, "
                      f"dSub {r['delta_sub_vs_on_db']} dB, dVoice {r['delta_voice_vs_on_db']} dB, "
                      f"step {r['voice_step_max_db']} dB, GR {r['limiter_gr_max_db']} dB")
        elif name == "presets_v030.csv":
            for r in rows:
                print(f"  {r['item']} {r['config']}: mean {r['balance_mean_db']} dB, "
                      f"abs {r['balance_abs_mean_db']} dB, max {r['balance_max_abs_db']} dB, "
                      f"side {r['side_out_pct']} %, clip {r['hard_clip']}")
        elif name == "tail_v030.csv":
            for r in rows:
                print(f"  {r['version']}: 0.5-0.85s {r['tail_0.5_0.85s_db']} dBFS, "
                      f"2.5-3.0s {r['tail_2.5_3.0s_db']} dBFS, held {r['tail_held_ticks']} ticks")
        elif name == "performance_v030.csv":
            for r in rows:
                print(f"  {r['config']}: {r['mean_realtime_x']}x (min {r['min_item_realtime_x']}x)")
        else:
            for r in rows:
                print("  ", {k: r[k] for k in list(r)[:7]})


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "docs/measurements/v030")
