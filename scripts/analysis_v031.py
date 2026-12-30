#!/usr/bin/env python3
"""Résumé et contrôle de cohérence des mesures v0.31 (docs/measurements/v031/ab_v031.csv)."""
import csv
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CSV_PATH = os.path.join(ROOT, "docs", "measurements", "v031", "ab_v031.csv")


def avg(rows, key):
    return sum(float(r[key]) for r in rows) / len(rows) if rows else 0.0


def worst(rows, key, highest=True):
    if not rows:
        return 0.0
    vals = [float(r[key]) for r in rows]
    return max(vals) if highest else min(vals)


def main():
    if not os.path.exists(CSV_PATH):
        print("CSV introuvable :", CSV_PATH, file=sys.stderr)
        return 1
    with open(CSV_PATH, newline="", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    print("Lignes :", len(rows), "(attendu 54 = 9 items × 2 versions × 3 modes)")
    errors = []
    if len(rows) != 54:
        errors.append("nombre de lignes inattendu")
    if any(int(r["hard_clip"]) != 0 for r in rows):
        errors.append("écrêtage dur détecté")
    if max(float(r["max_peak"]) for r in rows) > 0.971:
        errors.append("crête > 0,971")
    print("\nSynthèse par version et mode (moyenne 9 items) :")
    header = ("version", "style", "az_abs", "az_max", "orbite", "largeur", "air", "gestes/8s", "durée_geste_s",
              "GR_moy_db", "GR_max_db", "voix_p05", "pas_voix_max", "wet_actif_%", "wet_min_db", "basses_actif_%")
    print(" | ".join(f"{h:>12}" for h in header))
    for ver in ("v030", "v031"):
        for sty in ("DIRECTOR", "CINEMATIC", "DREAMSCAPE"):
            sub = [r for r in rows if r["version"] == ver and r["style"] == sty]
            vals = (
                ver, sty, f"{avg(sub, 'az_abs'):.3f}", f"{avg(sub, 'az_max'):.3f}", f"{avg(sub, 'mean_orbit'):.3f}",
                f"{avg(sub, 'mean_wide'):.3f}", f"{avg(sub, 'mean_air'):.3f}", f"{avg(sub, 'gesture_runs'):.2f}",
                f"{avg(sub, 'mean_gesture_s'):.2f}", f"{avg(sub, 'limiter_gr_max_db'):.2f}",
                f"{worst(sub, 'limiter_gr_max_db'):.2f}", f"{avg(sub, 'voice_p05_db'):.2f}",
                f"{avg(sub, 'voice_step_max_db'):.2f}", f"{avg(sub, 'wet_guard_active_pct'):.1f}",
                f"{worst(sub, 'wet_guard_min_db', highest=False):.2f}", f"{avg(sub, 'bass_guard_active_pct'):.1f}",
            )
            print(" | ".join(f"{v:>12}" for v in vals))
    print("\nContrôles :")
    if errors:
        for e in errors:
            print("  ÉCHEC :", e)
        return 2
    print("  OK : 54 lignes, 0 écrêtage dur, crête ≤ 0,971")
    return 0


if __name__ == "__main__":
    sys.exit(main())
