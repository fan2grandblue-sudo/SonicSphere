#!/usr/bin/env python3
"""Analyse V0.37 — lit docs/measurements/v037/*.csv et produit les graphiques SVG.

Usage : python3 scripts/analysis_v037.py
Sortie : docs/measurements/v037/charts/*.svg + « Contrôles V0.37 OK » si tout est présent.
Données synthétiques JVM uniquement (pas de Pixel 6a, pas de Android 16, pas de morceaux originaux).
"""
import csv, os, sys, math

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "docs", "measurements", "v037")
CHARTS = os.path.join(DIR, "charts")
os.makedirs(CHARTS, exist_ok=True)

REQUIRED_CSV = [
    "peak_guard_ab_v037.csv", "peak_guard_timeline_v037.csv", "ab_v037.csv", "ab_summary_v037.csv",
    "bass_vocal_v037.csv", "bass_vocal_stages_v037.csv", "balance_v037.csv",
    "balance_stages_v037.csv", "balance_stages_summary_v037.csv", "performance_v037.csv",
    "memory_v037.csv", "startup_v037.csv", "startup_midstream_v037.csv",
]
REQUIRED_WAV_PREFIX = ["pg_original", "pg_A", "pg_B", "pg_C", "pg_D", "pg_E", "bv_", "bench_"]


def rows(name):
    with open(os.path.join(DIR, name), newline="") as f:
        return list(csv.DictReader(f))


def fnum(x, default=0.0):
    try:
        return float(x)
    except Exception:
        return default


def esc(s):
    return str(s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def svg_start(w, h, title):
    return [f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">',
            f'<rect width="{w}" height="{h}" fill="#0e1116"/>',
            f'<text x="16" y="26" fill="#e8eef7" font-family="sans-serif" font-size="17" font-weight="bold">{esc(title)}</text>']


def axes(parts, x0, y0, w, h, ymin, ymax, ylab):
    parts.append(f'<line x1="{x0}" y1="{y0}" x2="{x0}" y2="{y0+h}" stroke="#44506a"/>')
    parts.append(f'<line x1="{x0}" y1="{y0+h}" x2="{x0+w}" y2="{y0+h}" stroke="#44506a"/>')
    for k in range(5):
        v = ymin + (ymax - ymin) * k / 4.0
        y = y0 + h - h * k / 4.0
        parts.append(f'<line x1="{x0}" y1="{y:.1f}" x2="{x0+w}" y2="{y:.1f}" stroke="#222b3a"/>')
        parts.append(f'<text x="{x0-6}" y="{y+4:.1f}" fill="#93a4bf" font-family="monospace" font-size="10" text-anchor="end">{v:.2f}</text>')
    parts.append(f'<text x="{x0+6}" y="{y0+12}" fill="#93a4bf" font-family="sans-serif" font-size="11">{esc(ylab)}</text>')


def polyline(parts, pts, x0, y0, w, h, ymin, ymax, color, width=1.5):
    d = []
    for i, v in enumerate(pts):
        x = x0 + w * i / max(1, len(pts) - 1)
        y = y0 + h - h * (v - ymin) / (ymax - ymin) if ymax != ymin else y0 + h / 2
        d.append(f"{x:.1f},{y:.1f}")
    parts.append(f'<polyline fill="none" stroke="{color}" stroke-width="{width}" points="{" ".join(d)}"/>')


def bars(parts, labels, series, x0, y0, w, h, ymin, ymax, ylab):
    axes(parts, x0, y0, w, h, ymin, ymax, ylab)
    n = len(labels); ns = len(series)
    gw = w / n
    bw = gw * 0.8 / ns
    colors = ["#4da3ff", "#ffb84d", "#5fd38d", "#ef6f8a", "#b48cff", "#4fd6d6"]
    for si, (sname, vals) in enumerate(series):
        for i, v in enumerate(vals):
            x = x0 + gw * i + gw * 0.1 + bw * si
            vv = max(ymin, min(ymax, v))
            bh = h * (vv - ymin) / (ymax - ymin) if ymax != ymin else 0
            y = y0 + h - bh
            parts.append(f'<rect x="{x:.1f}" y="{y:.1f}" width="{bw-1:.1f}" height="{bh:.1f}" fill="{colors[si % len(colors)]}"><title>{esc(sname)} {esc(labels[i])} = {v:.3f}</title></rect>')
        lx = x0 + 130 + si * 150
        parts.append(f'<rect x="{lx}" y="{y0+h+20}" width="10" height="10" fill="{colors[si % len(colors)]}"/>')
        parts.append(f'<text x="{lx+14}" y="{y0+h+29}" fill="#c9d6e8" font-family="sans-serif" font-size="11">{esc(sname)}</text>')
    for i, lab in enumerate(labels):
        x = x0 + gw * (i + 0.5)
        parts.append(f'<text x="{x:.1f}" y="{y0+h+14}" fill="#c9d6e8" font-family="sans-serif" font-size="10" text-anchor="middle">{esc(lab)}</text>')


def write_svg(name, parts):
    parts.append("</svg>")
    with open(os.path.join(CHARTS, name), "w") as f:
        f.write("\n".join(parts))


def chart_peak_guard_timeline():
    r = rows("peak_guard_timeline_v037.csv")
    t = [fnum(x["time_ms"]) for x in r]
    n = len(r)
    W, H = 1100, 760
    p = svg_start(W, H, "V0.37 Peak Guard — chronologie (basses, voix, gains, déclenchements)")
    panels = [
        ("Énergie basses (dBFS)", [fnum(x["bass_rms_db"]) for x in r], -60, 0),
        ("Énergie voix (dBFS)", [fnum(x["voice_rms_db"]) for x in r], -60, 0),
        ("Gain limiteur basses + garde TP V0.37 (dB)", [fnum(x["low_lim_gain_db"]) for x in r] + [fnum(x["tp_guard_gain_db_v037"]) for x in r], -3, 0.5),
    ]
    x0, w, h = 70, 980, 170
    for pi, (lab, vals, lo, hi) in enumerate(panels):
        y0 = 55 + pi * 225
        if pi == 2:
            axes(p, x0, y0, w, h, lo, hi, lab)
            polyline(p, [fnum(x["low_lim_gain_db"]) for x in r], x0, y0, w, h, lo, hi, "#5fd38d", 1.6)
            polyline(p, [fnum(x["tp_guard_gain_db_v037"]) for x in r], x0, y0, w, h, lo, hi, "#ef6f8a", 1.4)
            polyline(p, [fnum(x["tp_guard_gain_db_v036"]) for x in r], x0, y0, w, h, lo, hi, "#ffb84d", 1.1)
            p.append(f'<text x="{x0+120}" y="{y0+14}" fill="#5fd38d" font-family="sans-serif" font-size="11">limiteur basses (vert)</text>')
            p.append(f'<text x="{x0+320}" y="{y0+14}" fill="#ef6f8a" font-family="sans-serif" font-size="11">garde TP V0.37 (rose)</text>')
            p.append(f'<text x="{x0+520}" y="{y0+14}" fill="#ffb84d" font-family="sans-serif" font-size="11">garde TP V0.36 (orange)</text>')
        else:
            axes(p, x0, y0, w, h, lo, hi, lab)
            polyline(p, vals, x0, y0, w, h, lo, hi, "#4da3ff" if pi == 0 else "#b48cff", 1.5)
    # triggers panel
    y0 = 55 + 3 * 225
    axes(p, x0, y0, w, h, 0, 1.15, "Déclenchements garde TP (V0.36 orange / V0.37 rose)")
    for i in range(n):
        for key, col, dy in [("trigger_v036", "#ffb84d", 0), ("trigger_v037", "#ef6f8a", 6)]:
            if fnum(r[i][key]) > 0.5:
                x = x0 + w * i / max(1, n - 1)
                p.append(f'<line x1="{x:.1f}" y1="{y0+h}" x2="{x:.1f}" y2="{y0+h-45}" stroke="{col}" stroke-width="1.5"/>')
    p.append(f'<text x="{x0+w-150}" y="{y0+h-10}" fill="#93a4bf" font-family="monospace" font-size="10">{t[0]:.0f} → {t[-1]:.0f} ms</text>')
    write_svg("peak_guard_timeline_v037.svg", p)


def chart_peak_guard_ab():
    r = rows("peak_guard_ab_v037.csv")
    labels = [x["config"].split("_")[0] for x in r]
    p = svg_start(1100, 720, "V0.37 Peak Guard — configurations A/B/C/D/E")
    bars(p, labels, [
        ("garde TP active %", [fnum(x["guard_active_pct"]) for x in r]),
        ("limiteur basses actif %", [fnum(x["low_lim_active_pct"]) for x in r]),
        ("déclenchements /10", [fnum(x["guard_trigger_runs"]) / 10.0 for x in r]),
    ], 70, 55, 980, 220, 0, 25, "Activité (%)")
    bars(p, labels, [
        ("réduction max garde (dB)", [fnum(x["guard_max_red_db"]) for x in r]),
        ("delta voix (dB)", [fnum(x["voice_delta_db"]) for x in r]),
        ("delta basses (dB)", [fnum(x["bass_delta_db"]) for x in r]),
        ("crête vrai pic", [fnum(x["true_peak_est"]) for x in r]),
    ], 70, 370, 980, 220, -1.6, 1.2, "Amplitude")
    write_svg("peak_guard_ab_v037.svg", p)


def chart_ab_comparison():
    s = rows("ab_summary_v037.csv")
    styles = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]
    vers = ["v034", "v035", "v036", "v037"]
    def vals(key, st):
        return [fnum(next(x for x in s if x["version"] == v and x["style"] == st)[key]) for v in vers]
    p = svg_start(1100, 900, "V0.37 comparaison A/B — V0.34 / V0.35 / V0.36 / V0.37 (16 items × 3 modes)")
    bars(p, styles, [("V0.34", [vals("voice_step_max_steady_db", st)[0] for st in styles]),
                     ("V0.35", [vals("voice_step_max_steady_db", st)[1] for st in styles]),
                     ("V0.36", [vals("voice_step_max_steady_db", st)[2] for st in styles]),
                     ("V0.37", [vals("voice_step_max_steady_db", st)[3] for st in styles])], 70, 55, 980, 190, 0, 4.0, "Stabilité voix : variation max hors démarrage (dB)")
    bars(p, styles, [("delta voix V0.37", [vals("delta_voice_db", st)[3] for st in styles]),
                     ("delta basses V0.37", [vals("delta_bass_db", st)[3] for st in styles]),
                     ("delta voix V0.34", [vals("delta_voice_db", st)[0] for st in styles]),
                     ("delta basses V0.34", [vals("delta_bass_db", st)[0] for st in styles])], 70, 315, 980, 190, -0.4, 2.2, "Énergie relative à l'original (dB)")
    bars(p, styles, [("pan V0.35", [fnum(next(x for x in s if x["version"] == "v035" and x["style"] == st)["pan_excursion_db"]) for st in styles]),
                     ("pan V0.37", [vals("pan_excursion_db", st)[3] for st in styles]),
                     ("côté V0.35 (%)", [vals("side_out_pct", st)[1] for st in styles]),
                     ("côté V0.37 (%)", [vals("side_out_pct", st)[3] for st in styles])], 70, 575, 980, 190, 0, 32, "Restauration spatiale (dB / %)")
    bars(p, styles, [("garde TP active V0.36 %", [vals("true_peak_guard_active_pct", st)[2] for st in styles]),
                     ("garde TP active V0.37 %", [vals("true_peak_guard_active_pct", st)[3] for st in styles]),
                     ("limiteur basses V0.37 %", [vals("low_limiter_active_pct", st)[3] for st in styles]),
                     ("crête V0.37", [vals("true_peak_est", st)[3] for st in styles])], 70, 835 - 45, 980, 140, 0, 22, "Garde TP / limiteur basses (%)")
    write_svg("ab_comparison_v037.svg", p)


def chart_bass_vocal():
    b = rows("bass_vocal_v037.csv")
    styles = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]
    vers = ["v034", "v035", "v036", "v037"]
    def agg(v, st, key):
        xs = [fnum(x[key]) for x in b if x["version"] == v and x["style"] == st and "hard" not in x["signal"]]
        return sum(xs) / max(1, len(xs))
    p = svg_start(1100, 720, "V0.37 stabilité basses/voix — 11 signaux × 3 modes")
    bars(p, styles, [(v, [agg(v, st, "voice_step_steady_db") for st in styles]) for v in vers], 70, 55, 980, 220, 0, 3.5, "Variation voix hors démarrage (dB)")
    bars(p, styles, [("Δ voix " + v, [agg(v, st, "delta_voice_db") for st in styles]) for v in ["v034", "v036", "v037"]] +
                    [("Δ basses " + v, [agg(v, st, "delta_bass_db") for st in styles]) for v in ["v034", "v036", "v037"]], 70, 370, 980, 220, -0.6, 1.6, "Énergie relative (dB)")
    write_svg("bass_vocal_v037.svg", p)
    st = rows("bass_vocal_stages_v037.csv")
    labels = []
    for x in st:
        lab = x["stage"]
        if lab not in labels:
            labels.append(lab)
    p = svg_start(1100, 760, "V0.37 audit par étage — 11 signaux (moyenne)")
    def aggstage(lab, key):
        xs = [fnum(x[key]) for x in st if x["stage"] == lab]
        return sum(xs) / max(1, len(xs))
    bars(p, [l.split("_", 1)[0] for l in labels], [
        ("Δ voix", [aggstage(l, "delta_voice_db") for l in labels]),
        ("Δ basses", [aggstage(l, "delta_bass_db") for l in labels]),
        ("variation voix", [aggstage(l, "voice_step_steady_db") for l in labels]),
    ], 70, 55, 980, 250, -1.0, 3.0, "Étages 1→5 (dB)")
    bars(p, [l.split("_", 1)[0] for l in labels], [
        ("TP estimé", [aggstage(l, "true_peak_est") for l in labels]),
        ("pic max", [aggstage(l, "max_peak") for l in labels]),
    ], 70, 390, 980, 250, 0, 2.0, "Pics par étage (linéaire)")
    write_svg("bass_vocal_stages_v037.svg", p)


def chart_balance():
    r = rows("balance_v037.csv")
    styles = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]
    p = svg_start(1100, 760, "V0.37 équilibre stéréo — 10 signaux × 3 modes")
    def centered(st, idx):
        row = next(x for x in r if x["signal"] == "centered" and x["style"] == st)
        return fnum(list(row.values())[idx])
    cols = list(r[0].keys())
    i35 = cols.index("v035_bias_db"); i36 = cols.index("v036_bias_db"); i37 = cols.index("v037_bias_db")
    bars(p, styles, [("centré V0.35", [abs(centered(st, i35)) for st in styles]),
                     ("centré V0.36", [abs(centered(st, i36)) for st in styles]),
                     ("centré V0.37", [abs(centered(st, i37)) for st in styles])], 70, 55, 980, 220, 0, 1.3, "|Biais centré| (dB)")
    def avgcol(st, name):
        xs = [fnum(x[name]) for x in r if x["style"] == st and "hard" not in x["signal"]]
        return sum(xs) / max(1, len(xs))
    bars(p, styles, [("excursion V0.36", [avgcol(st, "v036_pan_excursion_db") for st in styles]),
                     ("excursion V0.37", [avgcol(st, "v037_pan_excursion_db") for st in styles])], 70, 345, 980, 170, 0, 15, "Excursion panoramique moyenne (dB)")
    for st in styles:
        for x in r:
            if x["signal"] == "stereo_movement" and x["style"] == st:
                pass
    mov = [next(x for x in r if x["signal"] == "stereo_movement" and x["style"] == st) for st in styles]
    bars(p, styles, [("mouvement V0.36", [fnum(x["v036_pan_excursion_db"]) for x in mov]),
                     ("mouvement V0.37", [fnum(x["v037_pan_excursion_db"]) for x in mov])], 70, 565, 980, 170, 0, 42, "Mouvement stéréo : excursion (dB)")
    write_svg("balance_v037.svg", p)
    ss = rows("balance_stages_summary_v037.csv")
    labels = [x["signal"] for x in ss]
    p = svg_start(1100, 700, "V0.37 audit par étage — panoramique et pics (CINEMATIC)")
    bars(p, labels, [("pic étage après TP", [fnum(x["stage_peak_after_tp"]) for x in ss]),
                     ("pic final", [fnum(x["final_peak"]) for x in ss])], 70, 55, 980, 230, 0, 1.05, "Pics (linéaire)")
    bars(p, labels, [("ratio excursion préservée", [min(6.0, fnum(x["pan_preserved_ratio"])) for x in ss])], 70, 390, 980, 190, 0, 6.2, "Ratio excursion sortie/entrée")
    write_svg("balance_stages_v037.svg", p)


def chart_performance():
    r = rows("performance_v037.csv")
    labels = [x["config"].replace("_", "\n") for x in r]
    p = svg_start(1100, 430, "V0.37 performance — vitesse temps réel (×) sur JVM desktop")
    bars(p, [x["config"] for x in r], [("moyenne ×", [fnum(x["mean_realtime_x"]) for x in r]),
                                       ("pire item ×", [fnum(x["min_item_realtime_x"]) for x in r])], 70, 55, 980, 250, 0, 45, "Temps réel (×)")
    write_svg("performance_v037.svg", p)


def chart_startup():
    r = rows("startup_v037.csv")
    p = svg_start(1100, 560, "V0.37 démarrage SMART — premier bloc actif, latence, continuuité")
    bars(p, [x["style"] for x in r], [("fade entrée ms", [fnum(x["startup_fade_ms"]) for x in r]),
                                      ("fade wet ms", [fnum(x["startup_wet_ms"]) for x in r]),
                                      ("fade wet V0.36 ms", [fnum(x["v036_startup_wet_ms"]) for x in r]),
                                      ("latence chaîne ms", [fnum(x["chain_latency_ms"]) for x in r])], 70, 55, 980, 220, 0, 220, "Durée / latence (ms)")
    bars(p, [x["style"] for x in r], [("Δ RMS démarrage (dB)", [abs(fnum(x["activation_rms_delta_db"])) for x in r]),
                                      ("blocs neutres", [fnum(x["neutral_blocks_before_usable"]) for x in r])], 70, 350, 980, 140, 0, 3.0, "Continuité")
    write_svg("startup_v037.svg", p)


def main():
    missing = [n for n in REQUIRED_CSV if not os.path.isfile(os.path.join(DIR, n))]
    if missing:
        print("FICHIERS CSV MANQUANTS:", missing); sys.exit(1)
    wavs = os.listdir(os.path.join(DIR, "wav")) if os.path.isdir(os.path.join(DIR, "wav")) else []
    missing_wav = [p for p in REQUIRED_WAV_PREFIX if not any(w.startswith(p) and w.endswith(".wav") for w in wavs)]
    if missing_wav:
        print("FICHIERS WAV MANQUANTS (préfixes):", missing_wav); sys.exit(1)
    if len(wavs) < 20:
        print("TROP PEU DE WAV:", len(wavs)); sys.exit(1)
    chart_peak_guard_timeline(); chart_peak_guard_ab(); chart_ab_comparison()
    chart_bass_vocal(); chart_balance(); chart_performance(); chart_startup()
    # ---- contrôles numériques de cohérence
    pg = {x["config"].split("_")[0]: x for x in rows("peak_guard_ab_v037.csv")}
    assert "A" in pg and "B" in pg and "C" in pg and "D" in pg, "configs Peak Guard A/B/C/D requises"
    assert fnum(pg["C"]["true_peak_est"]) > 1.0  # sans garde, crête > 1.0
    assert fnum(pg["D"]["true_peak_est"]) <= 1.0 and fnum(pg["E"]["true_peak_est"]) <= 1.0
    assert fnum(pg["B"]["bass_gr_corr"]) > 0.18 and fnum(pg["D"]["bass_gr_corr"]) > 0.30
    assert fnum(pg["E"]["guard_active_pct"]) < fnum(pg["D"]["guard_active_pct"])
    assert fnum(pg["E"]["low_lim_active_pct"]) > 1.0
    tl = rows("peak_guard_timeline_v037.csv")
    assert len(tl) >= 100 and any(fnum(x["trigger_v036"]) > 0 for x in tl) and any(fnum(x["trigger_v037"]) > 0 for x in tl)
    ab = rows("ab_v037.csv"); assert len(ab) == 192
    assert all(fnum(x["hard_clip"]) == 0 for x in ab)
    assert max(fnum(x["true_peak_est"]) for x in ab if x["version"] == "v037") <= 1.0
    s = rows("ab_summary_v037.csv"); assert len(s) == 12
    bv = rows("bass_vocal_v037.csv"); assert len(bv) == 132
    bal = rows("balance_v037.csv"); assert len(bal) == 30
    st = rows("startup_v037.csv"); assert len(st) == 3 and all(x["neutral_blocks_before_usable"] == "0" for x in st)
    mid = rows("startup_midstream_v037.csv")[0]; assert abs(fnum(mid["volume_delta_db"])) <= 2.0 and fnum(mid["gap_ms"]) < 3.0
    pref = rows("performance_v037.csv")
    r37 = sum(fnum(x["mean_realtime_x"]) * fnum(x["items"]) for x in pref if x["version"] == "v037") / 48.0
    assert r37 > 1.0
    print("Graphiques SVG générés :", len(os.listdir(CHARTS)))
    print("Contrôles V0.37 OK")


if __name__ == "__main__":
    main()
