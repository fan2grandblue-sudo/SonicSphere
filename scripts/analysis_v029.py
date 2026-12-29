#!/usr/bin/env python3
"""Analyse des mesures v0.29 — imprime tous les chiffres cités dans les documents v0.29.

Usage : python3 scripts/analysis_v029.py
Lit docs/measurements/v029/{stability,tail,ab_summary,modes,performance,gestures}_v029.csv
(écrits par V029StabilityTest et V029AbComparisonTest).
"""
import csv
import os
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
M = os.path.join(ROOT, "docs", "measurements", "v029")


def load(name):
    with open(os.path.join(M, name), newline="") as f:
        return list(csv.DictReader(f))


def f(r, k):
    v = r.get(k, "")
    return float(v) if v not in ("", "-", None) else float("nan")


def mean(xs):
    xs = [x for x in xs if x == x]
    return sum(xs) / len(xs) if xs else float("nan")


def fmt(x, n=2):
    return ("%." + str(n) + "f") % x


def main():
    st = load("stability_v029.csv")
    print("== STABILITÉ (stability_v029.csv) ==")
    for ver in ("v028", "v029"):
        rs = [r for r in st if r["version"] == ver]
        print("%s : hard_clip=%d  neutral max=%s %%  veto max=%s %%  rev_dropouts=%d  usable min=%s %%"
              % (ver, sum(int(r["hard_clip_samples"]) for r in rs),
                 max(f(r, "neutral_pct") for r in rs), max(f(r, "veto_pct") for r in rs),
                 sum(int(r["rev_dropouts"]) for r in rs), min(f(r, "usable_pct") for r in rs)))
    panel = ["hot_bass_voice_director", "hot_bass_voice_cinematic", "hot_bass_voice_dreamscape"]
    keys = ["delta_rms_db", "delta_sub_db", "delta_body_db", "delta_voice_db", "voice_p05_db",
            "voice_step_max_db", "voice_osc_per_min", "voice_bass_corr", "dyn_range_delta_db",
            "limiter_gr_max_db", "trim_pct", "neutral_pct", "veto_pct"]
    print("-- panneau basses lourdes (hot_bass_voice × 3 styles), moyennes v028 -> v029 --")
    for k in keys:
        a = mean(f(r, k) for r in st if r["version"] == "v028" and r["item"] in panel)
        b = mean(f(r, k) for r in st if r["version"] == "v029" and r["item"] in panel)
        print("  %-20s %8s -> %8s" % (k, fmt(a), fmt(b)))
    print("-- tous matériaux : moyennes v028 -> v029 --")
    for k in ["dyn_range_delta_db", "limiter_gr_max_db", "trim_pct", "neutral_pct", "veto_pct", "voice_p05_db", "voice_step_max_db"]:
        a = mean(f(r, k) for r in st if r["version"] == "v028")
        b = mean(f(r, k) for r in st if r["version"] == "v029")
        print("  %-20s %8s -> %8s" % (k, fmt(a), fmt(b)))
    print("-- v029 par matériau --")
    for r in st:
        if r["version"] == "v029":
            print("  %-34s dRMS %6s sub %6s voice %6s p05 %6s step %5s corr %5s dynD %6s GR %5s trim %5s neu %5s usable %5s"
                  % (r["item"], r["delta_rms_db"], r["delta_sub_db"], r["delta_voice_db"], r["voice_p05_db"],
                     r["voice_step_max_db"], r["voice_bass_corr"], r["dyn_range_delta_db"], r["limiter_gr_max_db"],
                     r["trim_pct"], r["neutral_pct"], r["usable_pct"]))

    print("\n== QUEUE DE RÉVERBÉRATION (tail_v029.csv) ==")
    for r in load("tail_v029.csv"):
        print("  %s : 0.15-0.35s %s dBFS | 0.5-0.85s %s | 1.1-1.6s %s | 2.5-3.0s %s | wet tenu %s ticks"
              % (r["version"], r["tail_0.15_0.35s_db"], r["tail_0.5_0.85s_db"], r["tail_1.1_1.6s_db"],
                 r["tail_2.5_3.0s_db"], r["tail_held_ticks"]))

    ab = load("ab_summary_v029.csv")
    print("\n== BANC A/B (ab_summary_v029.csv) ==")
    for cfg in ["v028_director", "v028_cinematic", "v028_dreamscape", "v029_director", "v029_cinematic", "v029_dreamscape"]:
        rs = [r for r in ab if r["config"] == cfg]
        print("%-15s clip=%d neutral≤%s%% veto≤%s%% dropouts=%d usable≥%s%% ΔRMS[%s..%s] Δsub[%s..%s] p05 min %s dynD moy %s GR max %s trim moy %s"
              % (cfg, sum(int(r["hard_clip_samples"]) for r in rs), fmt(max(f(r, "neutral_pct") for r in rs), 1),
                 fmt(max(f(r, "veto_pct") for r in rs), 1), sum(int(r["rev_dropouts"]) for r in rs),
                 fmt(min(f(r, "usable_pct") for r in rs), 1), fmt(min(f(r, "delta_rms_db") for r in rs)), fmt(max(f(r, "delta_rms_db") for r in rs)),
                 fmt(min(f(r, "delta_sub_db") for r in rs)), fmt(max(f(r, "delta_sub_db") for r in rs)),
                 fmt(min(f(r, "voice_p05_db") for r in rs)), fmt(mean(f(r, "dyn_range_delta_db") for r in rs)),
                 fmt(max(f(r, "limiter_gr_max_db") for r in rs), 1), fmt(mean(f(r, "trim_pct") for r in rs), 1)))

    mo = load("modes_v029.csv")
    print("\n== MODES ET GESTES (modes_v029.csv) ==")
    v29 = [r for r in mo if r["config"].startswith("v029_")]
    for style in ("DIRECTOR", "CINEMATIC", "DREAMSCAPE"):
        rs = [r for r in v29 if r["style"] == style]
        print("%-10s sideBoost %s dB | sideΔ %s pt | |az| moy %s max %s | corr out %s | reverbe moy %s dB | gestes: %s changements, %s types, durée moy %s s | sections %s, transitions %s"
              % (style, fmt(mean(f(r, "mean_side_boost_db") for r in rs)), fmt(mean(f(r, "side_delta_pct") for r in rs)),
                 fmt(mean(f(r, "mean_abs_az") for r in rs), 3), fmt(mean(f(r, "max_abs_az") for r in rs), 3),
                 fmt(mean(f(r, "corr_out") for r in rs)), fmt(mean(f(r, "mean_rev_db") for r in rs), 1),
                 fmt(mean(f(r, "gesture_changes") for r in rs), 1), fmt(mean(f(r, "gesture_distinct") for r in rs), 1),
                 fmt(mean(f(r, "mean_gesture_s") for r in rs), 1),
                 fmt(mean(f(r, "section_changes") for r in rs), 1), fmt(mean(f(r, "transition_onsets") for r in rs), 1)))
    print("-- v029 par matériau (DREAMSCAPE / CINEMATIC / DIRECTOR) --")
    for item in dict.fromkeys(r["item"] for r in v29):
        cells = []
        for style in ("DIRECTOR", "CINEMATIC", "DREAMSCAPE"):
            r = next(x for x in v29 if x["item"] == item and x["style"] == style)
            cells.append("%s: sideB %s sideΔ %s |az|max %s corr %s rev %s (plage %s dB) gestes %s/%s/%ss"
                         % (style[0], r["mean_side_boost_db"], r["side_delta_pct"], r["max_abs_az"], r["corr_out"],
                            r["mean_rev_db"], r["rev_range_db"], r["gesture_changes"], r["gesture_distinct"], r["mean_gesture_s"]))
        print("  %-23s %s" % (item[:23], " || ".join(cells)))

    print("\n== PERFORMANCE (performance_v029.csv, JVM desktop) ==")
    for r in load("performance_v029.csv"):
        print("  %-15s %s s audio / %s ms → %s× (min %s×)"
              % (r["config"], r["total_audio_s"], r["total_wall_ms"], r["mean_realtime_x"], r["min_item_realtime_x"]))

    g = load("gestures_structured_track_v029.csv")
    print("\n== GESTES SUR structured_track (36 s) ==")
    for style in ("DIRECTOR", "CINEMATIC", "DREAMSCAPE"):
        s = [r for r in g if r["style"] == style and f(r, "t_s") >= 1.5]
        changes = sum(1 for a, b in zip(s, s[1:]) if a["gesture"] != b["gesture"])
        seq = []
        for r in s:
            lab = r["gesture"] or "—"
            if not seq or seq[-1][0] != lab:
                seq.append([lab, 1])
            else:
                seq[-1][1] += 1
        txt = " ".join("%s(%ss)" % (lab, fmt(n * 0.064, 1)) for lab, n in seq)
        print("  %-10s %d changements : %s" % (style, changes, txt))


if __name__ == "__main__":
    sys.exit(main())
