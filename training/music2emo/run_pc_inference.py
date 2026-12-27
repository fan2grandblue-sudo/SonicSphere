#!/usr/bin/env python3
"""Run real Music2Emo inference on the PC and print reproducible results (v0.15).

Requires the upstream repository (https://github.com/AMAAI-Lab/Music2Emotion) and its Python
dependencies (torch 2.3.1+cpu, torchaudio 2.3.1+cpu, transformers 4.44.0, librosa, music21,
mir_eval, pretty_midi, chordparser, hydra-core, pytorch_lightning, gradio). MERT-v1-95M is
downloaded from Hugging Face on first run (CC BY-NC 4.0, ~360 MB).

Usage:
  python run_pc_inference.py --music2emo-dir /path/to/Music2Emotion --out results.json clip1.wav clip2.wav
"""
import argparse
import json
import os
import resource
import sys
import time


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--music2emo-dir", required=True)
    ap.add_argument("--out", default="results.json")
    ap.add_argument("audio", nargs="+")
    args = ap.parse_args()
    os.chdir(args.music2emo_dir)
    sys.path.insert(0, args.music2emo_dir)

    t0 = time.time()
    from music2emo import Music2emo
    m = Music2emo()
    load_s = time.time() - t0
    res = {
        "load_s": round(load_s, 2),
        "rss_mb_after_load": round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024.0, 1),
        "items": [],
    }
    for p in args.audio:
        t = time.time()
        out = m.predict(p)
        dt = time.time() - t
        mood = out.get("predicted_moods")
        if hasattr(mood, "tolist"):
            mood = mood.tolist()
        item = {
            "file": os.path.basename(p),
            "infer_s": round(dt, 2),
            "valence_1_9": round(float(out["valence"]), 4),
            "arousal_1_9": round(float(out["arousal"]), 4),
            "predicted_moods": mood,
            "rss_mb": round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024.0, 1),
        }
        res["items"].append(item)
        print("RESULT", json.dumps(item), flush=True)
    with open(args.out, "w") as f:
        json.dump(res, f, indent=2)
    print("SUMMARY", json.dumps(res), flush=True)


if __name__ == "__main__":
    main()
