#!/usr/bin/env python3
"""Analyse des mesures V0.35 (CSV produits par les tests JVM).

Usage : python3 scripts/analysis_v035.py [--markdown]
Lit docs/measurements/v035/ab_v035.csv, balance_v035.csv (si présent) et
preanalysis_v035.csv. Vérifie les invariants (0 écrêtage, crête <= 0,971, colonnes
finies) et imprime les moyennes par version/style. --markdown écrit les tableaux
Markdown dans docs/measurements/v035/tables_v035.md.
"""
import csv
import os
import sys
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
M = os.path.join(ROOT, "docs", "measurements", "v035")
VERSIONS = ["v030", "v033", "v034", "v035"]
STYLES = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]


def read(name):
    path = os.path.join(M, name)
    if not os.path.exists(path):
        return []
    with open(path, newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def f(row, key):
    try:
        return float(row[key])
    except (KeyError, ValueError):
        return 0.0


def mean(rows, key):
    return sum(f(r, key) for r in rows) / len(rows) if rows else 0.0


def main():
    markdown = "--markdown" in sys.argv
    rows = read("ab_v035.csv")
    errors = []
    if not rows:
        errors.append("ab_v035.csv absent")
    else:
        for r in rows:
            rid = f"{r['item']} {r['version']} {r['style']}"
            if r.get("hard_clip") != "0":
                errors.append(f"{rid}: hard clip")
            if f(r, "max_peak") > 0.971:
                errors.append(f"{rid}: max_peak {r['max_peak']}")
            if not (r.get("corr_out", "").replace("-", "").replace(".", "").isdigit()):
                errors.append(f"{rid}: corr_out non fini")
        v35 = [r for r in rows if r["version"] == "v035"]
        worst_tp = max(v35, key=lambda r: f(r, "true_peak_est"))
        print(f"Lignes A/B : {len(rows)} (V0.35 : {len(v35)}), 0 écrêtage, crête max "
              f"{max(f(r, 'max_peak') for r in rows):.4f} FS")
        print(f"True peak V0.35 pire : {f(worst_tp, 'true_peak_est'):.4f} "
              f"({worst_tp['item']} / {worst_tp['style']})")
        by = defaultdict(list)
        for r in rows:
            by[(r["version"], r["style"])].append(r)

        def table(cols, title):
            out = [f"### {title}", "", "| Métrique | " + " | ".join(
                f"{s[:3]} V{v[-2:]}" for v in VERSIONS for s in STYLES) + " |",
                "|---|" + "---|" * (len(VERSIONS) * len(STYLES))]
            for label, key in cols:
                vals = []
                for v in VERSIONS:
                    for s in STYLES:
                        vals.append(f"{mean(by[(v, s)], key):.3f}")
                out.append(f"| {label} | " + " | ".join(vals) + " |")
            return out

        cols = [
            ("True peak estimé pire (par style)", "x"),
        ]
        lines = []
        lines += ["## A/B V0.30 → V0.35 (moyennes 16 items × 3 modes)", ""]
        lines += ["| Métrique | " + " | ".join(
            f"{s[:3]} V{v[-2:]}" for v in VERSIONS for s in STYLES) + " |",
            "|---|" + "---|" * (len(VERSIONS) * len(STYLES))]
        metrics = [
            ("True peak estimé (max)", "true_peak_est", "max"),
            ("Garde true peak actif %", "true_peak_guard_active_pct", "mean"),
            ("Voix p05 (dB)", "voice_p05_db", "mean"),
            ("Variation vocale max (dB)", "voice_step_max_db", "mean"),
            ("Oscillations voix / min", "voice_osc_per_min", "mean"),
            ("Biais balance 1 s (dB)", "balance_err_bias_db", "mean"),
            ("Erreur balance abs 1 s (dB)", "balance_err_abs_db", "mean"),
            ("|Biais lent final| (dB)", "final_balance_abs_bias_db", "mean"),
            ("Pan excursion (dB)", "pan_excursion_db", "mean"),
            ("Pan vitesse (dB/s)", "pan_speed_db_s", "mean"),
            ("Side out (%)", "side_out_pct", "mean"),
            ("Corrélation sortie", "corr_out", "mean"),
            ("Azimut |moyen|", "az_abs", "mean"),
            ("Orbite moyenne", "mean_orbit", "mean"),
            ("Largeur moyenne (wide)", "mean_wide", "mean"),
            ("Air moyen", "mean_air", "mean"),
            ("Distance moyenne", "mean_dist", "mean"),
            ("Élévation moyenne", "mean_elev", "mean"),
            ("Gestes distincts", "gesture_distinct", "mean"),
            ("Gestes / 12 s", "gesture_runs", "mean"),
            ("Durée moy. geste (s)", "mean_gesture_s", "mean"),
            ("Trajectoires distinctes", "trajectory_distinct", "mean"),
            ("Δ basses (dB)", "delta_bass_db", "mean"),
            ("Δ voix (dB)", "delta_voice_db", "mean"),
            ("Limiteur repos moy. (dB)", "rest_lim_mean_db", "mean"),
            ("GR limiteur max moy. (dB)", "limiter_gr_max_db", "mean"),
        ]
        for label, key, fn in metrics:
            vals = []
            for v in VERSIONS:
                for s in STYLES:
                    rs = by[(v, s)]
                    if fn == "max":
                        vals.append(f"{max(f(r, key) for r in rs):.4f}" if rs else "—")
                    else:
                        vals.append(f"{mean(rs, key):.3f}" if rs else "—")
            lines.append(f"| {label} | " + " | ".join(vals) + " |")
        lines.append("")

        # True peak per item, worst V0.34 vs V0.35
        lines += ["## True peak : pires items V0.34 vs V0.35", "",
                  "| Item / mode | V0.34 | V0.35 |", "|---|---|---|"]
        for s in STYLES:
            a = {r["item"]: f(r, "true_peak_est") for r in by[("v034", s)]}
            b = {r["item"]: f(r, "true_peak_est") for r in by[("v035", s)]}
            top = sorted(b, key=lambda k: -b[k])[:4]
            for item in top:
                lines.append(f"| {item} / {s} | {a.get(item, 0):.4f} | {b[item]:.4f} |")
        lines.append("")

        # voice step per item CINE/DIR where V35 > V34
        lines += ["## Variations vocales max : items en hausse vs V0.34 (dB)", "",
                  "| Item / mode | V0.34 | V0.35 | Écart |", "|---|---|---|---|"]
        for s in STYLES:
            a = {r["item"]: f(r, "voice_step_max_db") for r in by[("v034", s)]}
            b = {r["item"]: f(r, "voice_step_max_db") for r in by[("v035", s)]}
            for item in sorted(b, key=lambda k: -(b[k] - a[k]))[:4]:
                lines.append(f"| {item} / {s} | {a[item]:.2f} | {b[item]:.2f} | {b[item]-a[item]:+.2f} |")
        lines.append("")

        text = "\n".join(lines)
        if markdown:
            with open(os.path.join(M, "tables_v035.md"), "w", encoding="utf-8") as fh:
                fh.write(text + "\n")
            print("écrit docs/measurements/v035/tables_v035.md")
        else:
            print("\n".join(lines[:34]))

    bal = read("balance_v035.csv")
    if bal:
        print(f"Balance : {len(bal)} lignes")
        bad = [r for r in bal if r.get("hard_clip") not in (None, "0")]
        if bad:
            errors.append(f"balance: {len(bad)} écrêtages")
    pre = read("preanalysis_v035.csv")
    if pre:
        print(f"Préanalyse : {len(pre)} lignes "
              f"({len(set(r.get('fixture', r.get('fixture_name', '')) for r in pre))} fixtures)")

    if errors:
        print("ERREURS :")
        for e in errors:
            print(" -", e)
        return 1
    print("Contrôles V0.35 OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
