#!/usr/bin/env python3
"""Analyse V0.42 — lit docs/measurements/v042/*.csv, produit les SVG et SUMMARY_V042.md.
Usage : python3 scripts/analysis_v042.py
Données JVM desktop synthétiques uniquement (pas Pixel 6a, pas d'écoute humaine).
"""
import csv, os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIR = os.path.join(ROOT, "docs", "measurements", "v042")
CHARTS = os.path.join(DIR, "charts")
os.makedirs(CHARTS, exist_ok=True)
STYLES = ["DIRECTOR", "CINEMATIC", "DREAMSCAPE"]

EXPECTED = [
    "balance_focus_v042.csv", "balance_stages_v042.csv", "balance_time_v042.csv",
    "bass_vocal_v042.csv", "bass_vocal_stages_v042.csv", "bass_vocal_stagestaps_v042.csv",
    "voice_limiter_corr_v042.csv", "ab_configs_v042.csv", "peak_guard_timeline_v042.csv",
    "distortion_v042.csv", "true_peak_estimator_v042.csv", "spatial_v042.csv",
    "preanalysis_v042.csv", "startup_v042.csv", "startup_midstream_v042.csv",
    "ab_v042.csv", "ab_summary_v042.csv", "performance_v042.csv", "memory_ab_v042.csv",
    "cpu_runs_v042.csv", "cpu_summary_v042.csv", "cpu_ablation_v042.csv", "micro_v042.csv",
    "memory_v042.csv", "focus_abc_v042.csv", "focus_abc_summary_v042.csv", "chain_tp_v042.csv",
]

def rows(name):
    p = os.path.join(DIR, name)
    if not os.path.exists(p):
        return []
    with open(p, newline="") as f:
        return list(csv.DictReader(f))

def fnum(x, d=0.0):
    try:
        return float(x)
    except Exception:
        return d

def mean(rs, k, flt=None):
    s = [fnum(x.get(k)) for x in rs if flt is None or flt(x)]
    return sum(s) / len(s) if s else 0.0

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
    if not pts:
        return
    d = []
    for i, v in enumerate(pts):
        x = x0 + w * i / max(1, len(pts) - 1)
        y = y0 + h - h * (v - ymin) / (ymax - ymin)
        d.append(f"{x:.1f},{y:.1f}")
    p.append(f'<polyline fill="none" stroke="{color}" stroke-width="{width}" points="{" ".join(d)}"/>')

def bars(p, labels, series, x0, y0, w, h, ymin, ymax, ylab):
    axes(p, x0, y0, w, h, ymin, ymax, ylab)
    n = max(1, len(labels)); ns = max(1, len(series)); gw = w / n; bw = gw * 0.82 / ns
    colors = ["#4da3ff", "#ffb84d", "#5fd38d", "#ef6f8a", "#b48cff", "#4fd6d6", "#f2e06b"]
    for si, (sname, vals) in enumerate(series):
        for i, v in enumerate(vals):
            x = x0 + gw * i + gw * 0.09 + bw * si
            vv = max(ymin, min(ymax, v))
            bh = h * (vv - ymin) / (ymax - ymin)
            y = y0 + h - bh
            p.append(f'<rect x="{x:.1f}" y="{y:.1f}" width="{bw-1:.1f}" height="{bh:.1f}" fill="{colors[si % len(colors)]}"><title>{esc(sname)} {esc(labels[i])} = {v:.3f}</title></rect>')
        lx = x0 + 30 + si * 150
        p.append(f'<rect x="{lx}" y="{y0+h+24}" width="10" height="10" fill="{colors[si % len(colors)]}"/>')
        p.append(f'<text x="{lx+14}" y="{y0+h+33}" fill="#c9d6e8" font-family="sans-serif" font-size="11">{esc(sname)}</text>')
    for i, lab in enumerate(labels):
        x = x0 + gw * (i + 0.5)
        p.append(f'<text x="{x:.1f}" y="{y0+h+16}" fill="#c9d6e8" font-family="sans-serif" font-size="10" text-anchor="middle">{esc(lab)}</text>')

def save(name, p):
    p.append("</svg>")
    with open(os.path.join(CHARTS, name), "w") as f:
        f.write("\n".join(p))

def chart_balance(md):
    r = rows("balance_focus_v042.csv")
    if not r:
        return
    def agg(v, s):
        sub = [x for x in r if x["version"] == v and x["style"] == s]
        return mean(sub, "abs_err_db")
    present = [v for v in ["v037", "v038", "v039", "v040", "v041", "v042"] if any(x["version"] == v for x in r)]
    p = svg_start(1100, 520, "V0.42 focus stéréo — erreur de fenêtre moyenne (22 signaux × 3 niveaux)")
    bars(p, STYLES, [(v, [mean([x for x in r if x["version"] == v and x["style"] == s], "win_err_mean_db") for s in STYLES]) for v in present], 70, 60, 960, 330, 0, 0.5, "dB (plus bas = plus fidèle)")
    save("balance_focus_v042.svg", p)
    md.append("## Focus stéréo (balance_focus_v042.csv)\n")
    md.append("| style | version | err abs moy (dB) | err fenêtre moy (dB) | err fenêtre max (dB) | biais moteur moyen (dB) | side moyen (%) |")
    md.append("|---|---|---:|---:|---:|---:|---:|")
    for s in STYLES:
        for v in present:
            sub = [x for x in r if x["version"] == v and x["style"] == s]
            md.append(f"| {s} | {v} | {mean(sub,'abs_err_db'):.3f} | {mean(sub,'win_err_mean_db'):.3f} | {max([fnum(x['win_err_max_db']) for x in sub], default=0):.3f} | {mean(sub,'engine_bias_db'):.3f} | {mean(sub,'side_out_pct'):.1f} |")
    md.append("")
    worst = max(r, key=lambda x: fnum(x["win_err_max_db"]) if x["version"] == "v042" else -1)
    md.append(f"Pire erreur de fenêtre V0.42 : {worst['signal']} / {worst['style']} = {worst['win_err_max_db']} dB.\n")

def chart_bass(md):
    r = rows("bass_vocal_v042.csv")
    if not r:
        return
    def m(v, s, k):
        return mean([x for x in r if x["version"] == v and x["style"] == s], k)
    vers = ["v034", "v037", "v038", "v040", "v041", "v042"]
    p = svg_start(1100, 520, "V0.42 voix/basses — variation vocale max hors démarrage (11 signaux)")
    bars(p, STYLES, [(v, [m(v, s, "voice_step_steady_db") for s in STYLES]) for v in vers], 70, 60, 960, 330, 0, 4.0, "dB")
    save("bass_vocal_v042.svg", p)
    p2 = svg_start(1100, 520, "V0.42 voix/basses — ducking voix/basses et p05 vocal (11 signaux)")
    bars(p2, STYLES, [("duck v0.38", [m("v038", s, "voice_duck_bass_db") for s in STYLES]),
                      ("duck v0.40", [m("v040", s, "voice_duck_bass_db") for s in STYLES]),
                      ("duck v0.41", [m("v041", s, "voice_duck_bass_db") for s in STYLES]),
                      ("duck v0.42", [m("v042", s, "voice_duck_bass_db") for s in STYLES]),
                      ("p05 v0.42", [m("v042", s, "voice_p05_db") for s in STYLES])], 70, 60, 960, 330, -0.8, 0.4, "dB")
    save("bass_duck_v042.svg", p2)
    md.append("## Voix et basses (bass_vocal_v042.csv, moyennes 11 signaux)\n")
    md.append("| style | version | step steady dB | p05 dB | delta voix dB | delta basses dB | ducking dB | low lim actif % | low lim GR max dB | TP max |")
    md.append("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    for s in STYLES:
        for v in vers:
            sub = [x for x in r if x["version"] == v and x["style"] == s]
            md.append(f"| {s} | {v} | {m(v,s,'voice_step_steady_db'):.3f} | {m(v,s,'voice_p05_db'):.3f} | {m(v,s,'delta_voice_db'):.3f} | {m(v,s,'delta_bass_db'):.3f} | {m(v,s,'voice_duck_bass_db'):.3f} | {m(v,s,'low_limiter_active_pct'):.1f} | {m(v,s,'low_limiter_max_red_db'):.2f} | {max([fnum(x['true_peak_est']) for x in sub], default=0):.4f} |")
    md.append("")
    st = rows("bass_vocal_stagestaps_v042.csv")
    if st:
        md.append("### Étapes voix/basses (bass_vocal_stagestaps_v042.csv, moyenne 5 signaux, CINEMATIC)\n")
        stages = list(dict.fromkeys(x["stage"] for x in st))
        md.append("| étape | delta voix dB | p05 voix dB | delta basses dB | TP |")
        md.append("|---|---:|---:|---:|---:|")
        for stage in stages:
            sub = [x for x in st if x["stage"] == stage]
            md.append(f"| {stage} | {mean(sub,'delta_voice_db'):.3f} | {mean(sub,'voice_gain_p05_db'):.3f} | {mean(sub,'delta_bass_db'):.3f} | {max([fnum(x['true_peak']) for x in sub], default=0):.4f} |")
        md.append("")

def chart_spatial(md):
    r = rows("spatial_v042.csv")
    if not r:
        return
    def m(v, s, k):
        return mean([x for x in r if x["version"] == v and x["style"] == s], k)
    p = svg_start(1100, 520, "V0.42 spatialisation — excursion de panoramique (8 items)")
    bars(p, STYLES, [(v, [m(v, s, "pan_excursion_db") for s in STYLES]) for v in ["v037", "v040", "v041", "v042"]], 70, 60, 960, 330, 0, 16, "dB")
    save("spatial_pan_v042.svg", p)
    p2 = svg_start(1100, 520, "V0.42 spatialisation — largeur side moyenne, vitesse et excursion de largeur")
    bars(p2, STYLES, [("side % v0.40", [m("v040", s, "side_mean_pct") for s in STYLES]),
                      ("side % v0.42", [m("v042", s, "side_mean_pct") for s in STYLES]),
                      ("widthExc v0.40", [m("v040", s, "width_excursion_pct") for s in STYLES]),
                      ("widthExc v0.42", [m("v042", s, "width_excursion_pct") for s in STYLES])], 70, 60, 960, 330, 0, 60, "%")
    save("spatial_width_v042.svg", p2)
    md.append("## Spatialisation (spatial_v042.csv, moyennes 8 items)\n")
    md.append("| style | version | pan exc dB | vitesse dB/s | side % | side exc % | width exc % | corr | az abs |")
    md.append("|---|---|---:|---:|---:|---:|---:|---:|---:|")
    for s in STYLES:
        for v in ["v037", "v039", "v040", "v041", "v042"]:
            md.append(f"| {s} | {v} | {m(v,s,'pan_excursion_db'):.2f} | {m(v,s,'pan_speed_db_s'):.2f} | {m(v,s,'side_mean_pct'):.2f} | {m(v,s,'side_excursion_pct'):.2f} | {m(v,s,'width_excursion_pct'):.2f} | {m(v,s,'corr_mean'):.3f} | {m(v,s,'az_abs'):.3f} |")
    md.append("")

def chart_protection(md):
    r = rows("ab_configs_v042.csv")
    if r:
        ids = ["A41_full_v042", "A39_full_v040", "A38_full_v038", "B_no_low_limiter", "F_no_tpguard_no_safety", "F_no_tpguard_safety", "G_tp_guard_only", "H_low_limiter_only", "I_rider_only", "J3_spatial_balance", "J4_spatial_balance_tp"]
        by = {x["config"]: x for x in r}
        labels = [i.replace("A41_full_v042", "A41").replace("A39_full_v040", "A40").replace("A38_full_v038", "A38").replace("F_no_tpguard_no_safety", "F sans TP").replace("F_no_tpguard_safety", "F+sécu").replace("G_tp_guard_only", "G TP seul").replace("H_low_limiter_only", "H low seul").replace("I_rider_only", "I rider seul").replace("B_no_low_limiter", "B sans low").replace("J3_spatial_balance", "J3 s+b").replace("J4_spatial_balance_tp", "J4 s+b+TP") for i in ids]
        p = svg_start(1100, 540, "V0.42 protections — true peak estimé par configuration (A–J + variantes V0.42)")
        bars(p, labels, [("true peak", [fnum(by[i]["true_peak_est"]) for i in ids])], 70, 60, 960, 350, 0.90, 1.32, "dBTP (estimateur 4× non certifié)")
        save("protection_v042.svg", p)
        md.append("## Protections A/B (ab_configs_v042.csv)\n")
        md.append("| config | variable | TP estimé | max peak | hard clip | voix delta dB | basses delta dB | voix step dB | voix p05 dB | duck dB | low lim % | low GR max dB | TP guard % | rest lim dB |")
        md.append("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
        for x in r:
            md.append(f"| {x['config']} | {x['single_variable']} | {fnum(x['true_peak_est']):.4f} | {fnum(x['max_peak']):.4f} | {x['hard_clip']} | {fnum(x['voice_delta_db']):.3f} | {fnum(x['bass_delta_db']):.3f} | {fnum(x['voice_step_steady_db']):.3f} | {fnum(x['voice_p05_db']):.3f} | {fnum(x['voice_duck_bass_db']):.3f} | {fnum(x['low_lim_active_pct']):.1f} | {fnum(x['low_lim_max_red_db']):.2f} | {fnum(x['tp_guard_active_pct']):.1f} | {fnum(x['rest_lim_mean_db']):.2f} |")
        md.append("")
    d = rows("distortion_v042.csv")
    if d:
        p = svg_start(1100, 560, "V0.42 distorsion — THD et IMD (dB, plus négatif = plus propre)")
        bars(p, [x["condition"] for x in d], [("THD", [fnum(x["thd_db"]) for x in d]), ("IMD", [fnum(x["imd_db"]) for x in d])], 70, 60, 960, 350, -170, 0, "dB")
        save("distortion_v042.svg", p)
        md.append("## Distorsion (distortion_v042.csv)\n")
        md.append("| test | condition | THD dB | IMD dB | TP estimé |")
        md.append("|---|---|---:|---:|---:|")
        for x in d:
            md.append(f"| {x['test']} | {x['condition']} | {fnum(x['thd_db']):.2f} | {fnum(x['imd_db']):.2f} | {fnum(x['true_peak_est']):.4f} |")
        md.append("")
    tp = rows("true_peak_estimator_v042.csv")
    if tp:
        md.append("## Estimateur true-peak (true_peak_estimator_v042.csv)\n")
        md.append("| signal | sample peak | 4× 12 taps | réf. 16× sinc | erreur est/réf dB |")
        md.append("|---|---:|---:|---:|---:|")
        for x in tp:
            md.append(f"| {x['signal']} | {fnum(x['segment_sample_peak']):.4f} | {fnum(x['estimator_4x_12tap']):.4f} | {fnum(x['reference_16x_sinc']):.4f} | {fnum(x['error_est_vs_ref_db']):.2f} |")
        md.append("")

def chart_cpu(md):
    r = rows("cpu_summary_v042.csv")
    if r:
        def med(v, s):
            for x in r:
                if x.get("version") == v and x.get("style") == s:
                    return fnum(x.get("wall_ms_median"))
            return 0.0
        p = svg_start(1100, 540, "V0.42 CPU JVM — médiane de temps de rendu (plus bas = plus rapide)")
        bars(p, STYLES, [(v, [med(v, s) for s in STYLES]) for v in ["v037", "v038", "v039", "v040", "v041", "v042"]], 70, 60, 960, 330, 0, 450, "ms (JVM desktop ; pas ART)")
        save("cpu_v042.svg", p)
        md.append("## CPU JVM (cpu_summary_v042.csv)\n")
        md.append("| style | version | médiane ms | moyenne ms | pire ms |")
        md.append("|---|---|---:|---:|---:|")
        for s in STYLES:
            for v in ["v037", "v038", "v039", "v040", "v041", "v042"]:
                x = next((z for z in r if z.get("version") == v and z.get("style") == s), None)
                if x:
                    md.append(f"| {s} | {v} | {fnum(x.get('wall_ms_median')):.1f} | {fnum(x.get('wall_ms_mean')):.1f} | {fnum(x.get('wall_ms_max')):.1f} |")
        md.append("")
    m = rows("micro_v042.csv")
    if m:
        md.append("## Micro-benchmarks (micro_v042.csv)\n")
        md.append("| composant | travail | médiane ms | métrique | valeur |")
        md.append("|---|---|---:|---|---:|")
        for x in m:
            md.append(f"| {x.get('component','')} | {x.get('work','')} | {fnum(x.get('ms_median')):.3f} | {x.get('metric','')} | {fnum(x.get('value')):.2f} |")
        md.append("")
    ab = rows("cpu_ablation_v042.csv")
    if ab:
        md.append("## Ablation CPU par étage (cpu_ablation_v042.csv, ms médianes)\n")
        md.append("| matériau | config | ms médiane | delta ms | delta % | temps réel × |")
        md.append("|---|---|---:|---:|---:|---:|")
        for x in ab:
            md.append(f"| {x['item']} | {x['config']} | {fnum(x['ms_median']):.2f} | {fnum(x['delta_vs_full_ms']):+.2f} | {fnum(x['delta_vs_full_pct']):+.1f} | {fnum(x['realtime_x']):.1f} |")
        md.append("")
    mm = rows("memory_v042.csv")
    if mm:
        md.append("## Mémoire (memory_v042.csv)\n")
        md.append("| mesure | valeur | unité | note |")
        md.append("|---|---:|---|---|")
        for x in mm:
            md.append(f"| {x.get('measure','')} | {x.get('value','')} | {x.get('unit','')} | {x.get('note','')} |")
        md.append("")
    ma = rows("memory_ab_v042.csv")
    if ma:
        md.append("## Mémoire banc A/B (memory_ab_v042.csv)\n")
        md.append("| runs | heap début MB | heap fin MB | delta MB | note |")
        md.append("|---:|---:|---:|---:|---|")
        for x in ma:
            md.append(f"| {x.get('bench_runs','')} | {x.get('jvm_heap_used_start_mb','')} | {x.get('jvm_heap_used_end_mb','')} | {x.get('jvm_heap_delta_mb','')} | {x.get('note','')} |")
        md.append("")

def chart_lifecycle(md):
    pa = rows("preanalysis_v042.csv")
    if pa:
        md.append("## Préanalyse (preanalysis_v042.csv)\n")
        md.append("| fichier | format | codec | SR | canaux | PCM s | événements | score | analyse ms | cache |")
        md.append("|---|---|---|---:|---:|---:|---:|---:|---:|---|")
        for x in pa:
            md.append(f"| {x['file']} | {x['format']} | {x['codec']} | {x['sample_rate']} | {x['channels']} | {x['pcm_s']} | {x['events']} | {x['score_events']} | {x['analysis_ms']} | {x['cache_hit']} |")
        md.append("")
    su = rows("startup_v042.csv")
    if su:
        md.append("## Démarrage (startup_v042.csv)\n")
        md.append("| style | 1er bloc actif | blocs neutres | ms neutres | delta 1er bloc dB | fade ms | wet ms | latence samples | latence ms | gap ms |")
        md.append("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|")
        for x in su:
            md.append(f"| {x['style']} | {x['first_block_active']} | {x['neutral_blocks_before_usable']} | {x['neutral_ms_before_usable']} | {x['first_block_delta_db']} | {x['startup_fade_ms']} | {x['startup_wet_ms']} | {x['chain_latency_samples']} | {x['chain_latency_ms']} | {x['gap_ms']} |")
        md.append("")
    sm = rows("startup_midstream_v042.csv")
    if sm:
        md.append("## Activation en cours de lecture (startup_midstream_v042.csv)\n")
        md.append("| bloc activation | step avant dB | autour dB | après dB | volume delta dB | gap ms | latence ms |")
        md.append("|---|---:|---:|---:|---:|---:|---:|")
        for x in sm:
            md.append(f"| {x['activation_block']} | {x['step_before']} | {x['step_around']} | {x['step_after']} | {x['volume_delta_db']} | {x['gap_ms']} | {x['latency_ms']} |")
        md.append("")

def chart_focus_abc(md):
    r = rows("focus_abc_summary_v042.csv")
    if r:
        vers = [v for v in ["v037", "v038", "v039", "v040", "v041", "v042"] if any(x["version"] == v for x in r)]
        p = svg_start(1100, 540, "V0.42 focus A/B/C same-trajectory bench — mean |B| and mean C error per mode")
        bars(p, STYLES, [(f"|B| {v}", [mean([x for x in r if x["version"] == v and x["style"] == s], "B_mean_abs_db") for s in STYLES]) for v in ["v040", "v041", "v042"]] +
                         [(f"C {v}", [mean([x for x in r if x["version"] == v and x["style"] == s], "C_mean_abs_db") for s in STYLES]) for v in ["v040", "v041", "v042"]], 70, 60, 960, 350, 0, 2.2, "dB")
        save("focus_abc_v042.svg", p)
        md.append("## Focus A/B/C, mêmes trajectoires (focus_abc_summary_v042.csv)\n")
        md.append("| style | version | B moyen signé |B| (dB) | B fenêtre moy (dB) | B pire fenêtre moy (dB) | C moyen (dB) | repos fenêtre moy (dB) | quiet legacy (dB) | pan C (dB) | side C (%) | side gelé (%) | TP max |")
        md.append("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
        for s in STYLES:
            for v in vers:
                sub = [x for x in r if x["version"] == v and x["style"] == s]
                if not sub: continue
                md.append(f"| {s} | {v} | {mean(sub,'B_mean_abs_db'):+.3f} | {mean(sub,'B_mean_abs_db'):.3f} | {mean(sub,'B_win_mean_db'):.3f} | {mean(sub,'B_win_max_db'):.3f} | {mean(sub,'C_mean_abs_db'):.3f} | {mean(sub,'rest_err_mean_db'):.3f} | {mean(sub,'legacy_quiet_drift_db'):+.3f} | {mean(sub,'pan_exc_motion_db'):.2f} | {mean(sub,'side_motion_pct'):.1f} | {mean(sub,'side_frozen_pct'):.1f} | {max([fnum(x['true_peak_max']) for x in sub], default=0):.4f} |")
        md.append("")

def chart_chain_tp(md):
    r = rows("chain_tp_v042.csv")
    if r:
        md.append("## True peak chaîne V036Chain V0.42 — preuve de l'artefact de frontière (chain_tp_v042.csv)\n")
        md.append("| sortie | 4× tableau complet | 4× intérieur | crête échantillonnée | pré-limiteur max | GR limiteur max dB | GR garde TP max dB | zéros d'alignement |")
        md.append("|---|---:|---:|---:|---:|---:|---:|---:|")
        for x in r:
            md.append(f"| {x['output']} | {fnum(x['full_array_4x']):.5f} | {fnum(x['interior_4x']):.5f} | {fnum(x['sample_peak']):.5f} | {fnum(x['pre_limiter_peak']):.5f} | {fnum(x['limiter_gr_max_db']):.3f} | {fnum(x['tp_guard_max_red_db']):.3f} | {x['latency_alignment_zero_fill_samples']} |")
        md.append("")

def main():
    missing = [f for f in EXPECTED if not os.path.exists(os.path.join(DIR, f))]
    md = ["# Résumé automatique des mesures V0.42\n",
          "Généré par `scripts/analysis_v042.py`. Mesures JVM desktop sur signaux synthétiques ; aucune écoute humaine, aucun Pixel 6a, aucun ART.\n"]
    if missing:
        md.append("Fichiers attendus absents au moment de l'exécution : " + ", ".join(missing) + "\n")
        print("ATTENTION fichiers absents :", ", ".join(missing))
    chart_balance(md); chart_bass(md); chart_spatial(md); chart_protection(md); chart_cpu(md); chart_lifecycle(md); chart_focus_abc(md); chart_chain_tp(md)
    with open(os.path.join(DIR, "SUMMARY_V042.md"), "w") as f:
        f.write("\n".join(md) + "\n")
    print("SUMMARY_V042.md et graphiques écrits dans", CHARTS)
    return 0 if not missing else 2

if __name__ == "__main__":
    sys.exit(main())
