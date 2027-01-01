#!/usr/bin/env python3
"""Analyse indépendante des CSV V0.36 (docs/measurements/v036/).
Usage : python3 scripts/analysis_v036.py [--markdown]
Vérifie 0 écrêtage, crêtes/true-peak bornés, colonnes finies, cohérence des comptes,
et imprime (ou écrit docs/measurements/v036/tables_v036.md) les moyennes clés.
"""
import csv, os, sys
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
M = os.path.join(ROOT, "docs", "measurements", "v036")
STYLES = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]

def read(name):
    p = os.path.join(M, name)
    if not os.path.exists(p): return []
    with open(p, newline="", encoding="utf-8") as f: return list(csv.DictReader(f))

def f(r, k):
    try: return float(r[k])
    except Exception: return float("nan")

def mean(rows, k):
    v = [f(r, k) for r in rows if r.get(k) not in (None, "")]
    return sum(v) / len(v) if v else float("nan")

def main():
    md = "--markdown" in sys.argv
    errors, lines = [], []
    ab = read("ab_v036.csv")
    if len(ab) != 144: errors.append(f"ab_v036: {len(ab)} lignes au lieu de 144")
    for r in ab:
        rid = f"{r['item']} {r['version']} {r['style']}"
        if r.get("hard_clip") != "0": errors.append(f"{rid}: hard clip")
        if f(r, "max_peak") > 0.971: errors.append(f"{rid}: max_peak {r['max_peak']}")
        if r["version"] == "v036" and f(r, "true_peak_est") > 1.0001: errors.append(f"{rid}: true_peak {r['true_peak_est']}")
        for k in ("voice_step_max_db", "voice_step_max_steady_db", "delta_bass_db", "pan_excursion_db", "corr_out"):
            if not (f(r, k) == f(r, k)): errors.append(f"{rid}: {k} non fini")
    by = defaultdict(list)
    for r in ab: by[(r["version"], r["style"])].append(r)
    v36 = [r for r in ab if r["version"] == "v036"]
    if v36:
        w = max(v36, key=lambda r: f(r, "true_peak_est"))
        lines.append(f"Lignes A/B : {len(ab)} (V0.36 : {len(v36)}), 0 écrêtage, crête max {max(f(r,'max_peak') for r in ab):.4f} FS")
        lines.append(f"True peak V0.36 pire : {f(w,'true_peak_est'):.4f} ({w['item']} / {w['style']})")
    keys = [("voice_step_max_steady_db", "Voix step max hors démarrage (dB)"), ("voice_step_max_db", "Voix step max brut (dB)"),
            ("voice_p05_db", "Voix p05 (dB)"), ("delta_voice_db", "Delta voix (dB)"), ("delta_bass_db", "Delta basses (dB)"),
            ("true_peak_est", "True peak max (dBFS lin.)"), ("pan_excursion_db", "Pan excursion (dB)"),
            ("side_out_pct", "Side (%)"), ("corr_out", "Corrélation"), ("az_abs", "Az |moy|"),
            ("final_balance_abs_bias_db", "|Biais balance final| (dB)"), ("final_balance_bias_db", "Biais balance final signé (dB)")]
    lines += ["", "| Métrique | " + " | ".join(f"{s[:3]} {v}" for v in ("v034","v035","v036") for s in STYLES) + " |",
              "|---|" + "---|" * 9]
    for k, label in keys:
        vals = []
        for v in ("v034","v035","v036"):
            for s in STYLES:
                sub = by[(v, s)]
                vals.append(f"{max(f(r,k) for r in sub):.3f}" if k == "true_peak_est" else f"{mean(sub,k):.3f}")
        lines.append(f"| {label} | " + " | ".join(vals) + " |")
    perf = defaultdict(lambda: [0.0, 0.0])
    for r in ab:
        perf[r["version"]][0] += f(r, "audio_s") * 1000.0
        perf[r["version"]][1] += f(r, "wall_ms")
    lines += ["", "| Version | Temps réel moyen (JVM desktop) |", "|---|---|"]
    for v in ("v034","v035","v036"):
        if perf[v][1] > 0: lines.append(f"| {v} | {perf[v][0]/perf[v][1]:.2f}× |")
    bal = read("balance_v036.csv")
    if len(bal) != 30: errors.append(f"balance_v036: {len(bal)} lignes au lieu de 30")
    lines += ["", "| Mode | |biais| V0.34 | |biais| V0.35 | |biais| V0.36 | Excursion V0.35 | Excursion V0.36 |", "|---|---|---|---|---|---|"]
    for s in STYLES:
        allr = [r for r in bal if r["style"] == s]; soft = [r for r in allr if r["signal"] not in ("centered", "pan_left_hard", "pan_right_hard")]
        if soft:
            lines.append(f"| {s} | " + " | ".join(f"{mean(soft,k):.3f}" for k in ("v034_bias_db","v035_bias_db","v036_bias_db")) +
                         f" | {mean(allr,'v035_pan_excursion_db'):.2f} | {mean(allr,'v036_pan_excursion_db'):.2f} |")
        for r in allr:
            if r["signal"] == "centered":
                lines.append(f"| {s} centré | — | {r['v035_bias_db']} | {r['v036_bias_db']} | — | — |")
    bv = read("bass_vocal_v036.csv")
    if bv:
        lines.append(f"\nBanc basses/voix : {len(bv)} lignes (11 signaux × 3 versions × 3 modes)")
        b36 = [r for r in bv if r["version"] == "v036"]
        if any(f(r, "hard_clip") != 0 for r in b36): errors.append("bass_vocal: hard clip")
        if any(f(r, "true_peak_est") > 1.0001 for r in b36): errors.append("bass_vocal: true peak > 1")
    st = read("bass_vocal_stages_v036.csv")
    if len(st) != 55: errors.append(f"bass_vocal_stages_v036: {len(st)} lignes au lieu de 55")
    tp = read("truepeak_perf_v036.csv")
    if tp:
        lines += ["\n| Garde | ms (8 s) | Temps réel |", "|---|---|---|"]
        for r in tp: lines.append(f"| {r['guard']} | {r['ms_median']} | {r['realtime_x']}× |")
    text = "\n".join(lines)
    print(text)
    if md:
        with open(os.path.join(M, "tables_v036.md"), "w", encoding="utf-8") as fh: fh.write(text + "\n")
        print("\nécrit docs/measurements/v036/tables_v036.md")
    if errors:
        print("\nERREURS :")
        for e in errors: print(" -", e)
        return 1
    print("\nContrôles V0.36 OK")
    return 0

if __name__ == "__main__":
    sys.exit(main())
