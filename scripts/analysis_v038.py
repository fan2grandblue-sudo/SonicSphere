#!/usr/bin/env python3
"""Analyse V0.38 — lit docs/measurements/v038/*.csv et produit les graphiques SVG.
Usage : python3 scripts/analysis_v038.py
Sortie : docs/measurements/v038/charts/*.svg. Données JVM synthétiques uniquement.
"""
import csv, os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "docs", "measurements", "v038")
CHARTS = os.path.join(DIR, "charts")
os.makedirs(CHARTS, exist_ok=True)

REQUIRED = [
    "ab_v038.csv", "ab_summary_v038.csv", "performance_v038.csv", "memory_v038.csv",
    "balance_v038.csv", "bass_vocal_v038.csv", "bass_vocal_stages_v038.csv",
    "peak_guard_ab_v038.csv", "peak_guard_timeline_v038.csv", "spatial_v038.csv",
    "preanalysis_v038.csv", "startup_v038.csv", "startup_midstream_v038.csv",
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
    n = len(labels); ns = len(series); gw = w / n; bw = gw * 0.8 / max(1, ns)
    colors = ["#4da3ff", "#ffb84d", "#5fd38d", "#ef6f8a", "#b48cff", "#4fd6d6"]
    for si, (sname, vals) in enumerate(series):
        for i, v in enumerate(vals):
            x = x0 + gw * i + gw * 0.1 + bw * si
            vv = max(ymin, min(ymax, v))
            bh = h * (vv - ymin) / (ymax - ymin) if ymax != ymin else 0
            y = y0 + h - bh
            p.append(f'<rect x="{x:.1f}" y="{y:.1f}" width="{bw-1:.1f}" height="{bh:.1f}" fill="{colors[si % len(colors)]}"><title>{esc(sname)} {esc(labels[i])} = {v:.3f}</title></rect>')
        lx = x0 + 130 + si * 150
        p.append(f'<rect x="{lx}" y="{y0+h+24}" width="10" height="10" fill="{colors[si % len(colors)]}"/>')
        p.append(f'<text x="{lx+14}" y="{y0+h+33}" fill="#c9d6e8" font-family="sans-serif" font-size="11">{esc(sname)}</text>')
    for i, lab in enumerate(labels):
        x = x0 + gw * (i + 0.5)
        p.append(f'<text x="{x:.1f}" y="{y0+h+16}" fill="#c9d6e8" font-family="sans-serif" font-size="10" text-anchor="middle">{esc(lab)}</text>')

def save(name, p):
    p.append("</svg>")
    with open(os.path.join(CHARTS, name), "w") as f:
        f.write("\n".join(p))

def timeline():
    r = rows("peak_guard_timeline_v038.csv")
    n = len(r)
    W, H = 1100, 760
    p = svg_start(W, H, "V0.38 protection — chronologie (basses, limiteur basses, garde true peak)")
    panels = [
        ("Énergie basses (dBFS)", [fnum(x["input_bass_rms_db"]) for x in r], -60, 0),
        ("Gain limiteur basses (dB)", [fnum(x["low_lim_gain_db"]) for x in r], -7, 1),
        ("Gain garde true peak (dB)", [fnum(x["tp_guard_gain_db"]) for x in r], -6, 1),
    ]
    cols = ["#4da3ff", "#ffb84d", "#5fd38d"]
    for i, (title, vals, lo, hi) in enumerate(panels):
        y0 = 60 + i * 225
        p.append(f'<text x="70" y="{y0-8}" fill="#c9d6e8" font-family="sans-serif" font-size="12">{esc(title)}</text>')
        axes(p, 70, y0, W - 110, 170, lo, hi, "")
        polyline(p, vals, 70, y0, W - 110, 170, lo, hi, cols[i], 1.4)
    p.append(f'<text x="70" y="{H-20}" fill="#93a4bf" font-family="sans-serif" font-size="10">0–8 s, résolution 10 ms, signal synthétique voix + kick + basses (JVM)</text>')
    save("peak_guard_timeline_v038.svg", p)

def balance():
    r = rows("balance_v038.csv")
    styles = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]
    def fmt(v, st):
        sub = [x for x in r if x["style"] == st and "_hard" not in x["signal"]]
        if v == "v037": return [sum(abs(fnum(x["v037_abs_err_db"])) for x in sub) / len(sub), sum(abs(fnum(x["v037_final_bias_db"])) for x in sub) / len(sub)]
        return [sum(abs(fnum(x["v038_abs_err_db"])) for x in sub) / len(sub), sum(abs(fnum(x["v038_final_bias_db"])) for x in sub) / len(sub)]
    p = svg_start(1100, 520, "V0.38 balance stéréo — erreur absolue et biais final (10 signaux, 3 modes)")
    bars(p, styles, [
        ("v0.37 err abs", [fmt("v037", s)[0] for s in styles]),
        ("v0.38 err abs", [fmt("v038", s)[0] for s in styles]),
        ("v0.37 |biais final|", [fmt("v037", s)[1] for s in styles]),
        ("v0.38 |biais final|", [fmt("v038", s)[1] for s in styles]),
    ], 70, 60, 960, 330, 0, 3.0, "dB")
    save("balance_v038.svg", p)

def bass():
    r = rows("bass_vocal_v038.csv")
    styles = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]
    def mean(v, st, k):
        sub = [x for x in r if x["version"] == v and x["style"] == st]
        return sum(fnum(x[k]) for x in sub) / max(1, len(sub))
    p = svg_start(1100, 520, "V0.38 voix / basses — variation vocale max hors démarrage et activité du limiteur basses")
    bars(p, styles, [
        ("v0.34 steady", [mean("v034", s, "voice_step_steady_db") for s in styles]),
        ("v0.36 steady", [mean("v036", s, "voice_step_steady_db") for s in styles]),
        ("v0.37 steady", [mean("v037", s, "voice_step_steady_db") for s in styles]),
        ("v0.38 steady", [mean("v038", s, "voice_step_steady_db") for s in styles]),
    ], 70, 60, 960, 330, 0, 4.0, "dB")
    save("bass_vocal_v038.svg", p)
    p2 = svg_start(1100, 520, "V0.38 limiteur basses — taux d'activité et réduction max (v0.37 vs v0.38)")
    bars(p2, styles, [
        ("v0.37 actif %", [mean("v037", s, "low_limiter_active_pct") for s in styles]),
        ("v0.38 actif %", [mean("v038", s, "low_limiter_active_pct") for s in styles]),
    ], 70, 60, 960, 330, 0, 30, "%")
    save("low_limiter_v038.svg", p2)

def ab():
    r = rows("ab_summary_v038.csv")
    vers = ["v034", "v035", "v036", "v037", "v038"]
    styles = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]
    def val(v, st, k):
        for x in r:
            if x["version"] == v and x["style"] == st: return fnum(x[k])
        return 0.0
    p = svg_start(1100, 520, "V0.38 comparaison A/B — variation vocale max hors démarrage (16 matériaux)")
    bars(p, vers, [(st, [val(v, st, "voice_step_max_steady_db") for v in vers]) for st in styles], 70, 60, 960, 330, 0, 4.0, "dB")
    save("ab_voice_v038.svg", p)
    p2 = svg_start(1100, 520, "V0.38 comparaison A/B — excursion de panoramique (16 matériaux)")
    bars(p2, vers, [(st, [val(v, st, "pan_excursion_db") for v in vers]) for st in styles], 70, 60, 960, 330, 0, 15.0, "dB")
    save("ab_spatial_v038.svg", p2)

def spatial():
    r = rows("spatial_v038.csv")
    vers = ["v034", "v035", "v036", "v037", "v038"]
    styles = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]
    def mean(v, st, k):
        sub = [x for x in r if x["version"] == v and x["style"] == st]
        return sum(fnum(x[k]) for x in sub) / max(1, len(sub))
    p = svg_start(1100, 520, "V0.38 spatialisation — excursion de panoramique par version et mode")
    bars(p, vers, [(st, [mean(v, st, "pan_excursion_db") for v in vers]) for st in styles], 70, 60, 960, 330, 0, 15.0, "dB")
    save("spatial_v038.svg", p)
    p2 = svg_start(1100, 520, "V0.38 spatialisation — largeur side moyenne par version et mode")
    bars(p2, vers, [(st, [mean(v, st, "side_mean_pct") for v in vers]) for st in styles], 70, 60, 960, 330, 0, 45.0, "%")
    save("spatial_side_v038.svg", p2)

def protection():
    r = rows("peak_guard_ab_v038.csv")
    ids = ["B_no_final_protection_no_safety", "G_spatial_only", "G_tp_guard_only", "C_no_low_limiter", "F_spatial_no_balance", "H_full_stage_v038", "H_full_chain_v038"]
    labels = ["B sans protect.", "G spatial seul", "G garde TP", "C sans lim. basses", "F sans balance", "H étage v38", "H chaîne v38"]
    by = {x["config"]: x for x in r}
    p = svg_start(1100, 520, "V0.38 protection — true peak estimé par configuration (signal chaud synthétique)")
    bars(p, labels, [("true peak", [fnum(by[i]["true_peak_est"]) for i in ids])], 70, 60, 960, 330, 0.9, 1.3, "dBTP")
    save("protection_v038.svg", p)

def main():
    missing = [f for f in REQUIRED if not os.path.isfile(os.path.join(DIR, f))]
    if missing:
        print("CSV manquants :", ", ".join(missing)); sys.exit(1)
    timeline(); balance(); bass(); ab(); spatial(); protection()
    print("Contrôles V0.38 OK —", len(os.listdir(CHARTS)), "graphiques SVG")

if __name__ == "__main__":
    main()
