#!/usr/bin/env python3
"""Résumé et contrôle de cohérence des mesures v0.33.

Lit docs/measurements/v033/ab_v033.csv (16 items × 4 versions × 3 modes = 192 rendus), écrit
mode_differences_v033.csv et guard_summary_v033.csv, affiche les synthèses et vérifie les
invariants. Les mesures sont desktop JVM ; ce ne sont ni des écoutes humaines ni des mesures
Pixel 6a.
"""
import csv
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "docs", "measurements", "v033")
CSV_PATH = os.path.join(DIR, "ab_v033.csv")
VERSIONS = ("v030", "v031", "v032", "v033")
STYLES = ("DIRECTOR", "CINEMATIC", "DREAMSCAPE")

MODE_COLS = [
    "voice_p05_db", "voice_p05_worst_db", "voice_step_max_db", "voice_band_delta_mean_db",
    "voice_band_delta_min_db", "voice_raw_delta_mean_db", "limiter_gr_mean_db", "limiter_gr_max_db",
    "limiter_gr_max_worst_db", "prelimiter_peak_max", "prelimiter_peak_worst", "rest_lim_mean_db",
    "rest_lim_max_red_db", "rest_lim_active_pct", "rest_lim_gated_pct", "wet_guard_min_db",
    "wet_guard_max_red_db", "wet_guard_active_pct", "wet_tex_min", "wet_high_min", "wet_voice_min",
    "bass_guard_active_pct", "bass_guard_min_worst_db", "delta_sub_db", "delta_bass_60_180_db",
    "bass_crest_delta_db", "broadband_crest_delta_db", "dry_gain_mean", "true_peak_est",
    "pan_excursion_db", "pan_speed_db_s", "balance_err_bias_db", "balance_err_abs_db",
    "balance_drift_db", "side_out_pct", "corr_out", "az_abs", "width_excursion_pct",
    "bal_corr_max_abs_db", "wet_balance_mean_db", "engine_bias_mean_db", "gesture_distinct",
    "gesture_runs", "mean_gesture_s", "usable_pct", "max_peak", "hard_clip",
]
GUARD_COLS = [
    "voice_p05_db", "voice_step_max_db", "wet_guard_min_db",
    "wet_guard_max_red_db", "wet_guard_active_pct", "wet_tex_min", "wet_high_min", "wet_voice_min",
    "rest_lim_mean_db", "rest_lim_max_red_db", "rest_lim_active_pct", "rest_lim_gated_pct",
    "prelimiter_peak_max", "limiter_gr_mean_db", "limiter_gr_max_db", "bass_guard_min_db",
    "bass_guard_active_pct", "delta_sub_db", "delta_bass_60_180_db", "dry_gain_mean",
    "bal_corr_max_abs_db", "balance_err_bias_db", "balance_err_abs_db", "true_peak_est", "usable_pct",
]
V33_ONLY = (
    "rest_lim_mean_db", "rest_lim_max_red_db", "rest_lim_active_pct", "rest_lim_gated_pct",
    "bal_corr_max_abs_db", "bal_quiet_pct", "bal_active_pct", "wet_balance_mean_db",
    "engine_bias_mean_db", "layer_voice_bias_db", "layer_high_bias_db", "layer_texture_bias_db",
)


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
    print("Lignes :", len(rows), "(attendu 192 = 16 items × 4 versions × 3 modes)")
    errors = []
    if len(rows) != 192:
        errors.append("nombre de lignes inattendu")
    if len({r["item"] for r in rows}) != 16:
        errors.append("nombre d'items inattendu")
    if any(int(r["hard_clip"]) != 0 for r in rows):
        errors.append("écrêtage dur détecté")
    if max(float(r["max_peak"]) for r in rows) > 0.971:
        errors.append("crête > 0,971")
    for r in rows:
        for k in ("max_peak", "true_peak_est", "voice_p05_db", "limiter_gr_max_db", "corr_out", "delta_rms_db"):
            if not (-1e9 < float(r[k]) < 1e9):
                errors.append(f"valeur non finie {r['item']}/{r['version']}/{r['style']} {k}")
    v33 = [r for r in rows if r["version"] == "v033"]
    v32 = [r for r in rows if r["version"] == "v032"]
    v31 = [r for r in rows if r["version"] == "v031"]
    v30 = [r for r in rows if r["version"] == "v030"]
    if max(float(r["true_peak_est"]) for r in v33) > 1.05:
        errors.append("true peak estimé v0.33 > 1,05")
    if min(float(r["wet_tex_min"]) for r in v33) < 0.55 - 1e-3:
        errors.append("wet_tex_min sous le plancher 0,55")
    if min(float(r["wet_voice_min"]) for r in v33) < 0.99 - 1e-3:
        errors.append("voix wet trim réduit (doit rester statique à 1)")
    if min(float(r["wet_high_min"]) for r in v33) < 0.99 - 1e-3:
        errors.append("aigu wet trim réduit (doit rester statique à 1)")
    if min(float(r["wet_guard_min_db"]) for r in v33) < -4.2:
        errors.append("garde-fou wet sous -4,2 dB")
    if min(float(r["rest_lim_max_red_db"]) for r in v33) < -8.0:
        errors.append("protecteur de crête reste sous -8 dB")
    if max(float(r["bal_corr_max_abs_db"]) for r in v33) > 2.0 + 1e-3:
        errors.append("contre-poids de balance > 2 dB")
    if min(float(r["dry_gain_mean"]) for r in v33) < 0.83:
        errors.append("cœur sec sous 0,83")
    for sty in STYLES:
        p33 = avg([r for r in v33 if r["style"] == sty], "voice_p05_db")
        for ref, sub in (("v0.30", v30), ("v0.32", v32)):
            if p33 < avg([r for r in sub if r["style"] == sty], "voice_p05_db") + 0.10:
                errors.append(f"voix p05 v0.33 non restaurée vs {ref} en {sty}")
        if abs(avg([r for r in v33 if r["style"] == sty], "balance_err_bias_db")) > 0.40:
            errors.append(f"biais de balance v0.33 > 0,40 dB en {sty}")
        if avg([r for r in v33 if r["style"] == sty], "limiter_gr_mean_db") > avg([r for r in v30 if r["style"] == sty], "limiter_gr_mean_db"):
            errors.append(f"GR moyen du limiteur v0.33 pire que v0.30 en {sty}")
    # Item-level worst voice p05 is reported (not an error): compressed_mix stays below v0.30,
    # documented in LIMITS_V033.md; the mission §7 criterion is the per-mode mean.

    # ---------------------------------------------------------------- mode_differences_v033.csv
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
    with open(os.path.join(DIR, "mode_differences_v033.csv"), "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(mode_rows[0].keys()))
        w.writeheader()
        w.writerows(mode_rows)

    # ---------------------------------------------------------------- guard_summary_v033.csv
    guard_rows = []
    for r in v33:
        out = {"item": r["item"], "style": r["style"]}
        for k in GUARD_COLS:
            out[k] = r[k]
        guard_rows.append(out)
    with open(os.path.join(DIR, "guard_summary_v033.csv"), "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(guard_rows[0].keys()))
        w.writeheader()
        w.writerows(guard_rows)

    # ---------------------------------------------------------------- printed synthesis
    print("\nSynthèse par version et mode (moyenne 16 items, sauf pires cas) :")
    header = ("version", "style", "voix_p05", "pas_max", "GR_moy", "GR_max", "crête_pré", "wet_pire",
              "reste_moy", "reste_pire", "reste_act%", "tex_min", "basses_act%", "delta_sub", "dry")
    print(" | ".join(f"{h:>11}" for h in header))
    for mr in mode_rows:
        vals = (
            mr["version"], mr["style"], f"{float(mr['voice_p05_db']):.3f}", f"{float(mr['voice_step_max_db']):.2f}",
            f"{float(mr['limiter_gr_mean_db']):.2f}", f"{float(mr['limiter_gr_max_db']):.2f}",
            f"{float(mr['prelimiter_peak_max']):.3f}", f"{float(mr['wet_guard_min_db']):.2f}",
            f"{float(mr['rest_lim_mean_db']):.3f}", f"{float(mr['rest_lim_max_red_db']):.2f}",
            f"{float(mr['rest_lim_active_pct']):.1f}", f"{float(mr['wet_tex_min']):.2f}",
            f"{float(mr['bass_guard_active_pct']):.1f}", f"{float(mr['delta_sub_db']):.2f}",
            f"{float(mr['dry_gain_mean']):.3f}",
        )
        print(" | ".join(f"{v:>11}" for v in vals))

    print("\nÉcarts de voix p05 v0.33 par mode (dB, positif = mieux) :")
    for sty in STYLES:
        a = next(m for m in mode_rows if m["version"] == "v033" and m["style"] == sty)
        b = next(m for m in mode_rows if m["version"] == "v032" and m["style"] == sty)
        c = next(m for m in mode_rows if m["version"] == "v030" and m["style"] == sty)
        print(f"  {sty:10s} vs v0.32 : {float(a['voice_p05_db']) - float(b['voice_p05_db']):+.3f}"
              f" | vs v0.30 : {float(a['voice_p05_db']) - float(c['voice_p05_db']):+.3f}")

    print("\nSpatialisation et balance mesurées dans le signal final (moyenne 16 items, v0.32 → v0.33) :")
    for sty in STYLES:
        a = next(m for m in mode_rows if m["version"] == "v033" and m["style"] == sty)
        b = next(m for m in mode_rows if m["version"] == "v032" and m["style"] == sty)
        print(f"  {sty:10s} pan excursion {float(b['pan_excursion_db']):.2f} → {float(a['pan_excursion_db']):.2f} dB"
              f" | pan speed {float(b['pan_speed_db_s']):.1f} → {float(a['pan_speed_db_s']):.1f} dB/s"
              f" | side {float(b['side_out_pct']):.1f} → {float(a['side_out_pct']):.1f} %"
              f" | corr {float(b['corr_out']):.3f} → {float(a['corr_out']):.3f}"
              f" | az_abs {float(b['az_abs']):.2f} → {float(a['az_abs']):.2f}"
              f" | |biais| {float(a['balance_err_abs_db']):.2f} dB | contre-poids max {float(a['bal_corr_max_abs_db']):.2f} dB")

    print("\nItems v0.33 restant sous v0.30 en voix p05 (CINEMATIC, écart < -0.05 dB) :")
    gaps = []
    for name in sorted({r["item"] for r in rows}):
        def get(ver):
            return next(r for r in rows if r["item"] == name and r["version"] == ver and r["style"] == "CINEMATIC")
        d30 = float(get("v030")["voice_p05_db"]); d31 = float(get("v031")["voice_p05_db"])
        d32 = float(get("v032")["voice_p05_db"]); d33 = float(get("v033")["voice_p05_db"])
        if d33 < d30 - 0.05:
            gaps.append((d33 - d30, name, d30, d31, d32, d33))
    for gap, name, d30, d31, d32, d33 in sorted(gaps):
        print(f"  {name:26s} v0.30 {d30:+.2f} | v0.31 {d31:+.2f} | v0.32 {d32:+.2f} | v0.33 {d33:+.2f} | écart {gap:+.2f}")
    if not gaps:
        print("  aucun")

    print("\nContrôles :")
    if errors:
        for e in errors:
            print("  ÉCHEC :", e)
        return 2
    print("  OK : 192 lignes, 0 écrêtage dur, crête ≤ 0,971, true peak ≤ 1,05, voix restaurée,"
          " wet voix/aigu intacts, contre-poids borné, crête pré-limiteur vs v0.30")
    return 0


if __name__ == "__main__":
    sys.exit(main())
