#!/usr/bin/env python3
"""Résumé et contrôle de cohérence des mesures v0.32.

Lit docs/measurements/v032/ab_v032.csv (16 items × 3 versions × 3 modes = 144 rendus), écrit
mode_differences_v032.csv et guard_summary_v032.csv, affiche les synthèses et vérifie les
invariants. Les mesures sont desktop JVM ; ce ne sont ni des écoutes humaines ni des mesures
Pixel 6a.
"""
import csv
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "docs", "measurements", "v032")
CSV_PATH = os.path.join(DIR, "ab_v032.csv")
VERSIONS = ("v030", "v031", "v032")
STYLES = ("DIRECTOR", "CINEMATIC", "DREAMSCAPE")

MODE_COLS = [
    "voice_p05_db", "voice_p05_worst_db", "voice_step_max_db", "voice_band_delta_mean_db",
    "voice_band_delta_min_db", "voice_raw_delta_mean_db", "limiter_gr_mean_db", "limiter_gr_max_db",
    "limiter_gr_max_worst_db", "prelimiter_peak_max", "prelimiter_peak_worst", "rest_lim_mean_db",
    "rest_lim_max_red_db", "rest_lim_active_pct", "wet_guard_min_db", "wet_guard_max_red_db",
    "wet_guard_active_pct", "wet_tex_min", "wet_high_min", "wet_voice_min", "bass_guard_active_pct",
    "bass_guard_min_worst_db", "delta_sub_db", "delta_bass_60_180_db", "bass_crest_delta_db",
    "broadband_crest_delta_db", "dry_gain_mean", "voice_conf_mean", "mid_wet_scale_mean", "az_abs",
    "mean_orbit", "mean_wide", "mean_air", "side_out_pct", "corr_out", "gesture_distinct", "gesture_runs",
    "mean_gesture_s", "usable_pct", "max_peak", "hard_clip",
]
GUARD_COLS = [
    "voice_p05_db", "voice_step_max_db", "voice_band_delta_min_db", "voice_raw_delta_mean_db",
    "wet_guard_min_db", "wet_guard_max_red_db", "wet_guard_active_pct", "wet_tex_min", "wet_high_min",
    "wet_voice_min", "rest_lim_mean_db", "rest_lim_max_red_db", "rest_lim_active_pct",
    "prelimiter_peak_max", "limiter_gr_mean_db", "limiter_gr_max_db", "bass_guard_min_db",
    "bass_guard_active_pct", "delta_sub_db", "delta_bass_60_180_db", "voice_conf_mean",
    "mid_wet_scale_mean", "dry_gain_mean", "usable_pct",
]


def avg(rows, key):
    return sum(float(r[key]) for r in rows) / len(rows) if rows else 0.0


def worst(rows, key, highest=True):
    if not rows:
        return 0.0
    vals = [float(r[key]) for r in rows]
    return max(vals) if highest else min(vals)


def fmt(v):
    return f"{v:.4f}"


def main():
    if not os.path.exists(CSV_PATH):
        print("CSV introuvable :", CSV_PATH, file=sys.stderr)
        return 1
    with open(CSV_PATH, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    print("Lignes :", len(rows), "(attendu 144 = 16 items × 3 versions × 3 modes)")
    errors = []
    if len(rows) != 144:
        errors.append("nombre de lignes inattendu")
    if len({r["item"] for r in rows}) != 16:
        errors.append("nombre d'items inattendu")
    if any(int(r["hard_clip"]) != 0 for r in rows):
        errors.append("écrêtage dur détecté")
    if max(float(r["max_peak"]) for r in rows) > 0.971:
        errors.append("crête > 0,971")
    for r in rows:
        for k in ("max_peak", "voice_p05_db", "limiter_gr_max_db", "corr_out", "delta_rms_db"):
            if not (-1e9 < float(r[k]) < 1e9):
                errors.append(f"valeur non finie {r['item']}/{r['version']}/{r['style']} {k}")
    v32 = [r for r in rows if r["version"] == "v032"]
    if min(float(r["wet_tex_min"]) for r in v32) < 0.55 - 1e-3:
        errors.append("wet_tex_min sous le plancher 0,55")
    if min(float(r["wet_guard_min_db"]) for r in v32) < -4.2:
        errors.append("garde-fou wet sous -4,2 dB")
    if min(float(r["rest_lim_max_red_db"]) for r in v32) < -8.0:
        errors.append("protecteur de crête reste sous -8 dB")
    if float(worst(v32, "prelimiter_peak_max")) > float(worst([r for r in rows if r["version"] == "v031"], "prelimiter_peak_max")):
        errors.append("crête pré-limiteur v0.32 pire que v0.31")
    if float(worst(v32, "limiter_gr_max_db")) > float(worst([r for r in rows if r["version"] == "v031"], "limiter_gr_max_db")):
        errors.append("GR max v0.32 pire que v0.31")

    # ---------------------------------------------------------------- mode_differences_v032.csv
    mode_rows = []
    for ver in VERSIONS:
        for sty in STYLES:
            sub = [r for r in rows if r["version"] == ver and r["style"] == sty]
            out = {"version": ver, "style": sty, "items": str(len(sub))}
            for k in MODE_COLS:
                if k == "voice_p05_worst_db":
                    out[k] = fmt(worst(sub, "voice_p05_db", highest=False))
                elif k == "limiter_gr_max_worst_db":
                    out[k] = fmt(worst(sub, "limiter_gr_max_db"))
                elif k == "prelimiter_peak_worst":
                    out[k] = fmt(worst(sub, "prelimiter_peak_max"))
                elif k == "bass_guard_min_worst_db":
                    out[k] = fmt(worst(sub, "bass_guard_min_db", highest=False))
                elif k == "hard_clip":
                    out[k] = str(sum(int(r["hard_clip"]) for r in sub))
                else:
                    out[k] = fmt(avg(sub, k))
            mode_rows.append(out)
    with open(os.path.join(DIR, "mode_differences_v032.csv"), "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(mode_rows[0].keys()))
        w.writeheader()
        w.writerows(mode_rows)

    # ---------------------------------------------------------------- guard_summary_v032.csv
    guard_rows = []
    for r in v32:
        out = {"item": r["item"], "style": r["style"]}
        for k in GUARD_COLS:
            out[k] = r[k]
        guard_rows.append(out)
    with open(os.path.join(DIR, "guard_summary_v032.csv"), "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(guard_rows[0].keys()))
        w.writeheader()
        w.writerows(guard_rows)

    # ---------------------------------------------------------------- printed synthesis
    print("\nSynthèse par version et mode (moyenne 16 items, sauf pires cas) :")
    header = ("version", "style", "voix_p05", "pas_max", "GR_moy", "GR_max", "crête_pré", "wet_eff", "wet_pire",
              "reste_moy", "reste_pire", "tex_min", "basses_act%", "delta_sub", "delta_60_180", "dry")
    print(" | ".join(f"{h:>11}" for h in header))
    for mr in mode_rows:
        vals = (
            mr["version"], mr["style"], f"{float(mr['voice_p05_db']):.3f}", f"{float(mr['voice_step_max_db']):.2f}",
            f"{float(mr['limiter_gr_mean_db']):.2f}", f"{float(mr['limiter_gr_max_db']):.2f}",
            f"{float(mr['prelimiter_peak_max']):.3f}", f"{float(mr['wet_guard_max_red_db']):.2f}",
            f"{float(mr['wet_guard_min_db']):.2f}", f"{float(mr['rest_lim_mean_db']):.3f}",
            f"{float(mr['rest_lim_max_red_db']):.2f}", f"{float(mr['wet_tex_min']):.2f}",
            f"{float(mr['bass_guard_active_pct']):.1f}", f"{float(mr['delta_sub_db']):.2f}",
            f"{float(mr['delta_bass_60_180_db']):.2f}", f"{float(mr['dry_gain_mean']):.3f}",
        )
        print(" | ".join(f"{v:>11}" for v in vals))

    print("\nÉcarts de voix p05 v0.32 vs v0.31 par mode (dB, positif = mieux) :")
    for sty in STYLES:
        a = next(m for m in mode_rows if m["version"] == "v032" and m["style"] == sty)
        b = next(m for m in mode_rows if m["version"] == "v031" and m["style"] == sty)
        c = next(m for m in mode_rows if m["version"] == "v030" and m["style"] == sty)
        print(f"  {sty:10s} vs v0.31 : {float(a['voice_p05_db']) - float(b['voice_p05_db']):+.3f}"
              f" | vs v0.30 : {float(a['voice_p05_db']) - float(c['voice_p05_db']):+.3f}")

    print("\nItems v0.32 restant sous v0.30 en voix p05 (CINEMATIC, écart < -0.05 dB) :")
    gaps = []
    for name in sorted({r["item"] for r in rows}):
        def get(ver):
            return next(r for r in rows if r["item"] == name and r["version"] == ver and r["style"] == "CINEMATIC")
        d30 = float(get("v030")["voice_p05_db"]); d31 = float(get("v031")["voice_p05_db"]); d32 = float(get("v032")["voice_p05_db"])
        if d32 < d30 - 0.05:
            gaps.append((d32 - d30, name, d30, d31, d32))
    for gap, name, d30, d31, d32 in sorted(gaps):
        print(f"  {name:26s} v0.30 {d30:+.2f} | v0.31 {d31:+.2f} | v0.32 {d32:+.2f} | écart {gap:+.2f}")
    if not gaps:
        print("  aucun")

    print("\nContrôles :")
    if errors:
        for e in errors:
            print("  ÉCHEC :", e)
        return 2
    print("  OK : 144 lignes, 0 écrêtage dur, crête ≤ 0,971, garde-fous bornés, crête/GR max v0.32 ≤ v0.31")
    return 0


if __name__ == "__main__":
    sys.exit(main())
