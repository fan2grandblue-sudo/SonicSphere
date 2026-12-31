#!/usr/bin/env python3
"""Résumé et contrôle de cohérence des mesures v0.34.

Lit docs/measurements/v034/ab_v034.csv (16 items × 4 versions × 3 modes = 192 rendus) et les CSV
associés (balance, spatial, distorsion, prélecture, performance, mémoire), affiche les synthèses
et vérifie les invariants. Mesures desktop JVM : ni écoutes humaines, ni mesures Pixel 6a.
"""
import csv
import os
import stat
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "docs", "measurements", "v034")
AB = os.path.join(DIR, "ab_v034.csv")
VERSIONS = ("v030", "v032", "v033", "v034")
STYLES = ("DIRECTOR", "CINEMATIC", "DREAMSCAPE")


def rows(name):
    path = os.path.join(DIR, name)
    if not os.path.exists(path):
        return []
    with open(path, newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def avg(rs, key):
    return sum(float(r[key]) for r in rs) / len(rs) if rs else 0.0


def main():
    if not os.path.exists(AB):
        print("CSV introuvable :", AB, file=sys.stderr)
        return 1
    tab = rows("ab_v034.csv")
    errors = []
    print("Lignes ab_v034 :", len(tab), "(attendu 192 = 16 items × 4 versions × 3 modes)")
    if len(tab) != 192:
        errors.append("nombre de lignes inattendu")
    if len({r["item"] for r in tab}) != 16:
        errors.append("nombre d'items inattendu")
    if any(int(r["hard_clip"]) != 0 for r in tab):
        errors.append("écrêtage dur détecté")
    if max(float(r["max_peak"]) for r in tab) > 0.971:
        errors.append("crête > 0,971 FS")
    for r in tab:
        for k in ("max_peak", "true_peak_est", "voice_p05_db", "limiter_gr_max_db", "corr_out", "delta_rms_db"):
            if not (-1e9 < float(r[k]) < 1e9):
                errors.append(f"valeur non finie {r['item']} {r['version']} {r['style']} {k}")
        if r["version"] == "v034":
            if float(r["wet_voice_min"]) < 0.999:
                errors.append(f"wet voix réduit {r['item']} {r['style']}")
            if float(r["wet_high_min"]) < 0.999:
                errors.append(f"wet aigu réduit {r['item']} {r['style']}")
            if float(r["dry_gain_mean"]) < 0.83:
                errors.append(f"dry core < 0,83 {r['item']} {r['style']}")
            if abs(float(r["corr_low_max_abs_db"])) > 2.401 or abs(float(r["corr_high_max_abs_db"])) > 2.401:
                errors.append(f"correction finale > 2,4 dB {r['item']} {r['style']}")
    print("Écarts v0.34 vs v0.33 / v0.30 (moyenne 16 items) :")
    for s in STYLES:
        r34 = [r for r in tab if r["style"] == s and r["version"] == "v034"]
        r33 = [r for r in tab if r["style"] == s and r["version"] == "v033"]
        r30 = [r for r in tab if r["style"] == s and r["version"] == "v030"]
        print(f"  {s:10s} voix p05 {avg(r34,'voice_p05_db'):+.3f} dB (v0.33 {avg(r33,'voice_p05_db'):+.3f}, "
              f"v0.30 {avg(r30,'voice_p05_db'):+.3f}) | pas vocal max {avg(r34,'voice_step_max_db'):.3f} dB "
              f"(v0.33 {avg(r33,'voice_step_max_db'):.3f})")
        print(f"             pan excursion {avg(r34,'pan_excursion_db'):.2f} dB (v0.33 {avg(r33,'pan_excursion_db'):.2f}) | "
              f"side {avg(r34,'side_out_pct'):.1f}% (v0.33 {avg(r33,'side_out_pct'):.1f}) | "
              f"corr {avg(r34,'corr_out'):.3f} (v0.33 {avg(r33,'corr_out'):.3f}) | largeur exc. "
              f"{avg(r34,'width_excursion_pct'):.1f} (v0.33 {avg(r33,'width_excursion_pct'):.1f})")
        print(f"             biais final {avg(r34,'balance_err_bias_db'):+.3f} dB (v0.33 {avg(r33,'balance_err_bias_db'):+.3f}) | "
              f"erreur abs. {avg(r34,'balance_err_abs_db'):.3f} (v0.33 {avg(r33,'balance_err_abs_db'):.3f}) | "
              f"GR moy. {avg(r34,'limiter_gr_mean_db'):.3f} (v0.30 {avg(r30,'limiter_gr_mean_db'):.3f}) | "
              f"GR max {avg(r34,'limiter_gr_max_db'):.3f} (v0.30 {avg(r30,'limiter_gr_max_db'):.3f})")
    print(f"Pires valeurs v0.34 : true-peak estimé {max(float(r['true_peak_est']) for r in tab if r['version']=='v034'):.4f}, "
          f"crête {max(float(r['max_peak']) for r in tab if r['version']=='v034'):.4f}, "
          f"GR max {max(float(r['limiter_gr_max_db']) for r in tab if r['version']=='v034'):.2f} dB")
    bal = rows("balance_v034.csv")
    if bal:
        print("Balance (8 signaux hors pans durs) :")
        for s in STYLES:
            sub = [r for r in bal if r["style"] == s and "_hard" not in r["signal"]]
            b33 = avg([r for r in sub], "v033_bias_db")
            print(f"  {s:10s} |biais| v0.33 {sum(abs(float(r['v033_bias_db'])) for r in sub)/len(sub):.3f} → "
                  f"v0.34 {sum(abs(float(r['v034_bias_db'])) for r in sub)/len(sub):.3f} dB")
    sp = rows("spatial_v034.csv")
    if sp:
        print(f"Spatial : {len(sp)} lignes ; prélecture profils : {len(rows('lookahead_profiles_v034.csv'))} ; "
              f"distorsion : {len(rows('distortion_v034.csv'))} ; performance : {len(rows('performance_v034.csv'))} ; "
              f"mémoire : {len(rows('memory_v034.csv'))}")
        wav_dir = os.path.join(DIR, "wav")
        wavs = [f for f in os.listdir(wav_dir) if f.endswith(".wav")] if os.path.isdir(wav_dir) else []
        total = sum(os.path.getsize(os.path.join(wav_dir, f)) for f in wavs)
        print(f"WAV : {len(wavs)} fichiers, {total} octets, 48 kHz / 16 bits stéréo")
    if errors:
        print("ERREURS :")
        for e in errors:
            print(" -", e)
        return 1
    print("Contrôles de cohérence : OK")
    return 0


if __name__ == "__main__":
    sys.exit(main())
