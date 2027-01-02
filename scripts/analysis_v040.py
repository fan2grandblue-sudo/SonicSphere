#!/usr/bin/env python3
"""Analyse V0.40 — lit docs/measurements/v040/*.csv, contrôle la cohérence et produit les SVG.
Usage : python3 scripts/analysis_v040.py
Données JVM desktop synthétiques uniquement (pas Pixel 6a, pas d'écoute).
"""
import csv, os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "docs", "measurements", "v040")
CHARTS = os.path.join(DIR, "charts")
os.makedirs(CHARTS, exist_ok=True)

REQUIRED = [
    "ab_v040.csv", "ab_summary_v040.csv", "performance_v040.csv", "memory_v040.csv", "memory_ab_v040.csv",
    "cpu_runs_v040.csv", "cpu_summary_v040.csv", "cpu_runs_v040_flag.csv", "cpu_summary_v040_flag.csv",
    "cpu_ablation_v040.csv", "micro_v040.csv",
    "balance_v040.csv", "balance_categories_v040.csv",
    "bass_vocal_v040.csv", "bass_vocal_stages_v040.csv", "voice_limiter_corr_v040.csv",
    "ab_configs_v040.csv", "peak_guard_timeline_v040.csv", "distortion_v040.csv", "true_peak_estimator_v040.csv",
    "spatial_v040.csv", "preanalysis_v040.csv", "startup_v040.csv", "startup_midstream_v040.csv",
]

def rows(name):
    with open(os.path.join(DIR, name), newline="") as f:
        return list(csv.DictReader(f))

def fnum(x, d=0.0):
    try:
        return float(x)
    except Exception:
        return d

def esc(s):
    return str(s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

def svg_start(w, h, title):
    return [f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">',
            f'<rect width="{w}" height="{h}" fill="#0e1116"/>',
            f'<text x="16" y="26" fill="#e8eef7" font-family="sans-serif" font-size="17" font-weight="bold">{esc(title)}</text>']

def axes(p, x0, y0, w, h, ymin, ymax, ylab):
    p.append(f'<line x1="{x0}" y1="{y0}" x2="{x0}" y2="{y0+h}" stroke="#44506a"/>')
    p.append(f'<line x1="{x0}" y1="{y0+h}" x2="{x0+w}" y2="{y0+h}" stroke="#44506a"/>')
    for k in range(5):
        v = ymin + (ymax - ymin) * k / 4.0
        y = y0 + h - h * k / 4.0
        p.append(f'<line x1="{x0}" y1="{y:.1f}" x2="{x0+w}" y2="{y:.1f}" stroke="#222b3a"/>')
        p.append(f'<text x="{x0-6}" y="{y+4:.1f}" fill="#93a4bf" font-family="monospace" font-size="10" text-anchor="end">{v:.2f}</text>')
    if ylab:
        p.append(f'<text x="{x0+6}" y="{y0+12}" fill="#93a4bf" font-family="sans-serif" font-size="11">{esc(ylab)}</text>')

def polyline(p, pts, x0, y0, w, h, ymin, ymax, color, width=1.5):
    d = []
    for i, v in enumerate(pts):
        x = x0 + w * i / max(1, len(pts) - 1)
        y = y0 + h - h * (v - ymin) / (ymax - ymin)
        d.append(f"{x:.1f},{y:.1f}")
    p.append(f'<polyline fill="none" stroke="{color}" stroke-width="{width}" points="{" ".join(d)}"/>')

def bars(p, labels, series, x0, y0, w, h, ymin, ymax, ylab):
    axes(p, x0, y0, w, h, ymin, ymax, ylab)
    n = len(labels); ns = len(series); gw = w / n; bw = gw * 0.82 / max(1, ns)
    colors = ["#4da3ff", "#ffb84d", "#5fd38d", "#ef6f8a", "#b48cff", "#4fd6d6", "#f2e06b"]
    for si, (sname, vals) in enumerate(series):
        for i, v in enumerate(vals):
            x = x0 + gw * i + gw * 0.09 + bw * si
            vv = max(ymin, min(ymax, v))
            bh = h * (vv - ymin) / (ymax - ymin) if ymax != ymin else 0
            y = y0 + h - bh
            p.append(f'<rect x="{x:.1f}" y="{y:.1f}" width="{bw-1:.1f}" height="{bh:.1f}" fill="{colors[si % len(colors)]}"><title>{esc(sname)} {esc(labels[i])} = {v:.3f}</title></rect>')
        lx = x0 + 30 + si * 135
        p.append(f'<rect x="{lx}" y="{y0+h+24}" width="10" height="10" fill="{colors[si % len(colors)]}"/>')
        p.append(f'<text x="{lx+14}" y="{y0+h+33}" fill="#c9d6e8" font-family="sans-serif" font-size="11">{esc(sname)}</text>')
    for i, lab in enumerate(labels):
        x = x0 + gw * (i + 0.5)
        p.append(f'<text x="{x:.1f}" y="{y0+h+16}" fill="#c9d6e8" font-family="sans-serif" font-size="10" text-anchor="middle">{esc(lab)}</text>')

def save(name, p):
    p.append("</svg>")
    with open(os.path.join(CHARTS, name), "w") as f:
        f.write("\n".join(p))

STYLES = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]

def cpu():
    r = rows("cpu_summary_v040.csv"); rf = rows("cpu_summary_v040_flag.csv")
    def med(rs, v, s): return next(fnum(x["wall_ms_median"]) for x in rs if x["version"] == v and x["style"] == s)
    p = svg_start(1100, 540, "V0.40 CPU JVM — médiane de temps de rendu (8 s, 6 matériaux × 5 passes)")
    bars(p, STYLES, [
        ("v0.37", [med(r, "v037", s) for s in STYLES]),
        ("v0.38", [med(r, "v038", s) for s in STYLES]),
        ("v0.39", [med(r, "v039", s) for s in STYLES]),
        ("v0.40", [med(r, "v040", s) for s in STYLES]),
        ("v0.40 flag JIT", [med(rf, "v040", s) for s in STYLES]),
    ], 70, 60, 960, 330, 0, 450, "ms (plus bas = plus rapide)")
    save("cpu_v040.svg", p)
    ab = rows("cpu_ablation_v040.csv")
    mats = list(dict.fromkeys(x["item"] for x in ab))
    cfgs = list(dict.fromkeys(x["config"] for x in ab))
    def delta(m, c):
        for x in ab:
            if x["item"] == m and x["config"] == c: return fnum(x["delta_vs_full_pct"])
        return 0.0
    p2 = svg_start(1100, 560, "V0.40 ablation par composant — variation de temps vs scène complète (%)")
    bars(p2, mats, [(c, [delta(m, c) for m in mats]) for c in cfgs if c != "full"], 70, 60, 960, 350, -35, 10, "% (négatif = plus rapide sans le composant)")
    save("cpu_ablation_v040.svg", p2)

def bass():
    r = rows("bass_vocal_v040.csv")
    def mean(v, st, k):
        sub = [x for x in r if x["version"] == v and x["style"] == st]
        return sum(fnum(x[k]) for x in sub) / max(1, len(sub))
    p = svg_start(1100, 520, "V0.40 voix — variation max hors démarrage (11 signaux, moyennes)")
    bars(p, STYLES, [(v, [mean(v, s, "voice_step_steady_db") for s in STYLES]) for v in ["v034", "v036", "v037", "v038", "v039", "v040"]], 70, 60, 960, 330, 0, 4.0, "dB")
    save("bass_vocal_v040.svg", p)
    p2 = svg_start(1100, 520, "V0.40 limiteur basses — activité moyenne (%) et réduction max (dB)")
    bars(p2, STYLES, [
        ("v0.37 actif %", [mean("v037", s, "low_limiter_active_pct") for s in STYLES]),
        ("v0.38 actif %", [mean("v038", s, "low_limiter_active_pct") for s in STYLES]),
        ("v0.39 actif %", [mean("v039", s, "low_limiter_active_pct") for s in STYLES]),
        ("v0.40 actif %", [mean("v040", s, "low_limiter_active_pct") for s in STYLES]),
        ("v0.40 |GR max|", [abs(mean("v040", s, "low_limiter_max_red_db")) * 10 for s in STYLES]),
    ], 70, 60, 960, 330, 0, 30, "% (GR max ×10)")
    save("low_limiter_v040.svg", p2)
    co = rows("voice_limiter_corr_v040.csv")
    def cmean(st, k):
        sub = [x for x in co if x["style"] == st]
        return sum(fnum(x[k]) for x in sub) / max(1, len(sub))
    p3 = svg_start(1100, 520, "V0.40 corrélation temporelle voix / protections (11 signaux, moyennes)")
    bars(p3, STYLES, [
        ("low limiter", [cmean(s, "corr_low_limiter") for s in STYLES]),
        ("rider/AGC", [cmean(s, "corr_rider") for s in STYLES]),
        ("rest limiter", [cmean(s, "corr_rest_limiter") for s in STYLES]),
    ], 70, 60, 960, 330, -0.4, 0.4, "coefficient de corrélation")
    save("voice_corr_v040.svg", p3)

def balance():
    r = rows("balance_v040.csv")
    def agg(st, v):
        sub = [x for x in r if x["style"] == st and not x["signal"].startswith("pan_") and "_hard" not in x["signal"] and x["signal"] != "stereo_movement"]
        return sum(fnum(x[f"{v}_abs_err_db"]) for x in sub) / max(1, len(sub))
    p = svg_start(1100, 520, "V0.40 balance — erreur absolue moyenne (signaux doux statiques, hors pans)")
    bars(p, STYLES, [(v, [agg(s, v) for s in STYLES]) for v in ["v036", "v037", "v038", "v039", "v040"]], 70, 60, 960, 330, 0, 1.8, "dB")
    save("balance_v040.svg", p)
    cat = rows("balance_categories_v040.csv")
    labels = [x["signal"] for x in cat]
    p2 = svg_start(1100, 520, "V0.40 balance — équilibre entrée / ON / OFF (servo vs mouvement)")
    bars(p2, labels, [
        ("entrée", [fnum(x["in_balance_db"]) for x in cat]),
        ("servo ON", [fnum(x["out_balance_on_db"]) for x in cat]),
        ("servo OFF", [fnum(x["out_balance_off_db"]) for x in cat]),
    ], 70, 60, 960, 330, -16, 16, "dB (L − R)")
    save("balance_categories_v040.svg", p2)

def ab():
    r = rows("ab_summary_v040.csv")
    vers = ["v034", "v035", "v036", "v037", "v038", "v039", "v040"]
    def val(v, st, k):
        for x in r:
            if x["version"] == v and x["style"] == st:
                if x.get(k) in (None, ""):
                    raise AssertionError(f"ab_summary_v040: colonne {k} vide pour {v}/{st}")
                return fnum(x[k])
        raise AssertionError(f"ab_summary_v040: version/style manquante {v}/{st} (pas de 0.0 silencieux)")
    p = svg_start(1100, 520, "V0.40 comparaison A/B — variation vocale max hors démarrage (16 items)")
    bars(p, vers, [(st, [val(v, st, "voice_step_max_steady_db") for v in vers]) for st in STYLES], 70, 60, 960, 330, 0, 4.0, "dB")
    save("ab_voice_v040.svg", p)
    p2 = svg_start(1100, 520, "V0.40 comparaison A/B — erreur absolue de balance (16 items)")
    bars(p2, vers, [(st, [val(v, st, "balance_err_abs_db") for v in vers]) for st in STYLES], 70, 60, 960, 330, 0, 1.0, "dB")
    save("ab_balance_v040.svg", p2)

def spatial():
    r = rows("spatial_v040.csv")
    vers = ["v034", "v035", "v036", "v037", "v038", "v039", "v040"]
    def mean(v, st, k):
        sub = [x for x in r if x["version"] == v and x["style"] == st]
        return sum(fnum(x[k]) for x in sub) / max(1, len(sub))
    p = svg_start(1100, 520, "V0.40 spatialisation — excursion de panoramique (8 items, moyennes)")
    bars(p, vers, [(st, [mean(v, st, "pan_excursion_db") for v in vers]) for st in STYLES], 70, 60, 960, 330, 0, 15.0, "dB")
    save("spatial_v040.svg", p)
    p2 = svg_start(1100, 520, "V0.40 spatialisation — largeur side moyenne (8 items, moyennes)")
    bars(p2, vers, [(st, [mean(v, st, "side_mean_pct") for v in vers]) for st in STYLES], 70, 60, 960, 330, 0, 45.0, "%")
    save("spatial_side_v040.svg", p2)

def protection():
    r = rows("ab_configs_v040.csv")
    by = {x["config"]: x for x in r}
    ids = ["A39_full_v040", "A38_full_v038", "B_no_low_limiter", "D_no_spatialisation", "F_no_tpguard_no_safety", "F_no_tpguard_safety", "G_tp_guard_only", "H_low_limiter_only", "I_rider_only", "J3_spatial_balance", "J4_spatial_balance_tp"]
    labels = ["A40", "A38", "B sans low", "D sans spatial", "F sans TP", "F+sécu.", "G TP seul", "H low seul", "I rider seul", "J3 s+b", "J4 s+b+TP"]
    p = svg_start(1100, 540, "V0.40 protections — true peak estimé par configuration (17 configs A–J)")
    bars(p, labels, [("true peak", [fnum(by[i]["true_peak_est"]) for i in ids])], 70, 60, 960, 350, 0.90, 1.32, "dBTP (estimé 4×)")
    save("protection_v040.svg", p)
    tl = rows("peak_guard_timeline_v040.csv")
    W, H = 1100, 760
    p2 = svg_start(W, H, "V0.40 protection — chronologie (basses, limiteur basses, garde true peak)")
    panels = [
        ("Énergie basses (dBFS)", [fnum(x["input_bass_rms_db"]) for x in tl], -60, 0),
        ("Gain limiteur basses (dB)", [fnum(x["low_lim_gain_db"]) for x in tl], -7, 1),
        ("Gain garde true peak (dB)", [fnum(x["tp_guard_gain_db"]) for x in tl], -6, 1),
    ]
    cols = ["#4da3ff", "#ffb84d", "#5fd38d"]
    for i, (title, vals, lo, hi) in enumerate(panels):
        y0 = 60 + i * 225
        p2.append(f'<text x="70" y="{y0-8}" fill="#c9d6e8" font-family="sans-serif" font-size="12">{esc(title)}</text>')
        axes(p2, 70, y0, W - 110, 170, lo, hi, "")
        polyline(p2, vals, 70, y0, W - 110, 170, lo, hi, cols[i], 1.4)
    p2.append(f'<text x="70" y="{H-20}" fill="#93a4bf" font-family="sans-serif" font-size="10">0–8 s, résolution 10 ms, signal synthétique voix + kick + basses (JVM)</text>')
    save("peak_guard_timeline_v040.svg", p2)

def distortion():
    r = rows("distortion_v040.csv")
    labels = [x["condition"] for x in r]
    p = svg_start(1100, 560, "V0.40 distorsion — THD et IMD séparées (dB, plus négatif = plus propre)")
    bars(p, labels, [
        ("THD", [fnum(x["thd_db"]) for x in r]),
        ("IMD", [fnum(x["imd_db"]) for x in r]),
    ], 70, 60, 960, 350, -170, 0, "dB")
    save("distortion_v040.svg", p)

def main():
    missing = [f for f in REQUIRED if not os.path.isfile(os.path.join(DIR, f))]
    if missing:
        print("CSV manquants :", ", ".join(missing)); sys.exit(1)
    # Consistency checks (do not hide failures).
    abr = rows("ab_v040.csv")
    assert len(abr) == 336, f"ab_v040: {len(abr)} lignes au lieu de 336"
    absum = rows("ab_summary_v040.csv")
    assert len(absum) == 21, f"ab_summary_v040: {len(absum)} lignes au lieu de 21"
    assert {x["version"] for x in absum} == {"v034", "v035", "v036", "v037", "v038", "v039", "v040"}, "ab_summary_v040: versions incomplètes"
    assert all(x["hard_clip"] == "0" for x in abr), "hard clip dans ab_v040"
    assert all(fnum(x["true_peak_est"]) <= 1.0001 for x in abr if x["version"] == "v040"), "true peak v040 > 1"
    assert len(rows("spatial_v040.csv")) == 168, f"spatial_v040: {len(rows('spatial_v040.csv'))} lignes au lieu de 168"
    assert len(rows("ab_configs_v040.csv")) == 17, "ab_configs_v040: 17 configs attendues"
    assert len(rows("bass_vocal_v040.csv")) == 231, "bass_vocal_v040: 231 lignes attendues"
    assert len(rows("balance_v040.csv")) == 36, "balance_v040: 36 lignes attendues (12 signaux × 3 modes)"
    assert len(rows("distortion_v040.csv")) == 13, "distortion_v040: 13 lignes attendues"
    assert len(rows("true_peak_estimator_v040.csv")) == 8, "true_peak_estimator_v040: 8 lignes attendues"
    cpu(); bass(); balance(); ab(); spatial(); protection(); distortion()
    n = len([f for f in os.listdir(CHARTS) if f.endswith(".svg")])
    print(f"Contrôles V0.40 OK — {n} graphiques SVG")

if __name__ == "__main__":
    main()
