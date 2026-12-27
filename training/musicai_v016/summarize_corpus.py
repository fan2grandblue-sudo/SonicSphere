#!/usr/bin/env python3
"""Summarise the v0.16 PC corpus evaluation (60 clips = 20 CC-BY 4.0 tracks x 3 windows of 10 s).

Reads artifacts/eval_quant_results.json (raw fp32 predictions + quantisation comparison + latencies)
and writes artifacts/corpus_results_v016.json with per-track stability, change detection and
latency statistics. PC measurements only: they do not replace Android/device measurements.
"""
import json, os, statistics as st

HERE = os.path.dirname(os.path.abspath(__file__))
src = json.load(open(os.path.join(HERE, "artifacts", "eval_quant_results.json")))
man = json.load(open(os.path.join(HERE, "artifacts", "corpus_manifest_v016.json")))
style = {t["title"]: t["style"] for t in man["tracks"]}

tracks = {}
for it in src["items"]:
    tr = tracks.setdefault(it["track"], {"track": it["track"], "style": style.get(it["track"].replace(".mp3", ""), "?"), "windows": []})
    tr["windows"].append({"window": it["window"], "valence": it["valence"], "arousal": it["arousal"], "top": it["top_emotions"][:3]})

m_corr = []
for tr in tracks.values():
    tr["windows"].sort(key=lambda w: w["window"])
    v = [w["valence"] for w in tr["windows"]]; a = [w["arousal"] for w in tr["windows"]]
    tr["valence_mean"] = round(st.mean(v), 3); tr["arousal_mean"] = round(st.mean(a), 3)
    tr["valence_range"] = round(max(v) - min(v), 3); tr["arousal_range"] = round(max(a) - min(a), 3)
    tr["top_mood_windows"] = [w["top"][0][0] for w in tr["windows"]]
    tr["mood_stable"] = len(set(tr["top_mood_windows"])) == 1
    m_corr.append(tr["valence_mean"])

items = list(tracks.values())
venue = [t for t in items if t["valence_mean"] > 0.3]
triste = [t for t in items if t["valence_mean"] < -0.1]
calme = [t for t in items if t["arousal_mean"] < 1.8]
energique = [t for t in items if t["arousal_mean"] > 2.9]
change_detected = 0
for t in items:
    ws = t["windows"]
    for i in range(1, len(ws)):
        dv = abs(ws[i]["valence"] - ws[i-1]["valence"]); da = abs(ws[i]["arousal"] - ws[i-1]["arousal"])
        # same thresholds as MusicAiAnalyzer (dVA in normalised 0..1 scale: valence /4, arousal /5)
        d_norm = ((dv/4.0)**2 + (da/5.0)**2) ** 0.5
        if d_norm >= 0.08:
            t.setdefault("inter_window_change", []).append({"from": i-1, "to": i, "d_va_norm": round(d_norm, 3)})
if any("inter_window_change" in t for t in items):
    change_detected = sum(1 for t in items if "inter_window_change" in t)

out = {
    "version": "v0.16.0-alpha01",
    "note": "PC evaluation (Linux x86_64, 4 threads, ONNX Runtime 1.32.0 CPU). Corpus: 20 Kevin MacLeod tracks CC BY 4.0 (3 windows of 10 s each at 20/50/80 % of the track = 60 clips). Audio files are not committed; see corpus_manifest_v016.json for SHA-256.",
    "corpus": {"tracks": len(items), "clips": src["clips"], "licence": "CC BY 4.0 (Kevin MacLeod, incompetech.com)"},
    "models": src["models"],
    "aggregate": {
        "valence_mean_across_tracks": round(st.mean([t["valence_mean"] for t in items]), 3),
        "arousal_mean_across_tracks": round(st.mean([t["arousal_mean"] for t in items]), 3),
        "tracks_positive_valence_gt_0_3": [t["track"] for t in venue],
        "tracks_negative_valence_lt_-0_1": [t["track"] for t in triste],
        "tracks_calm_arousal_lt_1_8": [t["track"] for t in calme],
        "tracks_energetic_arousal_gt_2_9": [t["track"] for t in energique],
        "tracks_with_stable_top_mood_across_3_windows": sum(1 for t in items if t["mood_stable"]),
        "tracks_with_inter_window_change_ge_0_08": change_detected,
        "median_valence_range_within_track": round(st.median([t["valence_range"] for t in items]), 3),
        "median_arousal_range_within_track": round(st.median([t["arousal_range"] for t in items]), 3),
    },
    "tracks": items,
}
json.dump(out, open(os.path.join(HERE, "artifacts", "corpus_results_v016.json"), "w"), indent=1, ensure_ascii=False)
print("AGG", json.dumps(out["aggregate"], ensure_ascii=False))
print("MODELS int8", {k: v for k, v in src["models"]["int8"].items()})
print("MODELS fp32", src["models"]["fp32"], "fp16", {k: v for k, v in src["models"]["fp16"].items() if k in ("median_ms","p95_ms","emb_cos_min","va_mae")})
for t in items:
    print(f'{t["track"][:28]:28s} {t["style"][:18]:18s} V={t["valence_mean"]:+.2f} A={t["arousal_mean"]:.2f} rngV={t["valence_range"]:.2f} rngA={t["arousal_range"]:.2f} top={t["top_mood_windows"]} chg={len(t.get("inter_window_change", []))}')
