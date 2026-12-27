#!/usr/bin/env python3
"""Download the v0.16 evaluation corpus (Kevin MacLeod, CC BY 4.0) and write a checksum manifest.

The audio files are NOT committed to the repository (size, third-party content). Only this
script and the resulting manifest/results are versioned, so the corpus can be rebuilt exactly.

Source : https://incompetech.com/music/royalty-free/  (Kevin MacLeod, CC BY 4.0)
Usage  : python fetch_corpus.py --dir /tmp/corpus/mp3 --out artifacts/corpus_manifest_v016.json
"""
import argparse
import hashlib
import json
import os
import urllib.parse
import urllib.request

# (title, intended style / situation in the corpus)
TRACKS = [
    ("Relaxing Piano Music", "calm instrumental piano"),
    ("Sincerely", "calm melodic piano"),
    ("Canon in D Major", "classical canon"),
    ("Hall of the Mountain King", "classical / orchestral drama"),
    ("Prelude and Action", "orchestral action / cinematic"),
    ("Impact Moderato", "cinematic tension"),
    ("The Descent", "dark cinematic"),
    ("Volatile Reaction", "trailer / tension"),
    ("Carefree", "upbeat pop / ukulele"),
    ("Monkeys Spinning Monkeys", "playful pop"),
    ("Funkorama", "funk"),
    ("Hard Boiled", "funk / retro"),
    ("Bass Walker", "funky bass instrumental"),
    ("Electro Cabello", "electronic"),
    ("Neon Laser Horizon", "electronic synthwave"),
    ("Raving Energy", "energetic electronic"),
    ("Future Gladiator", "energetic electronic / epic"),
    ("Cyborg Ninja", "energetic rock / electronic"),
    ("Ouroboros", "atmospheric electronic"),
    ("Scheming Weasel faster", "quirky / playful"),
]


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()
    os.makedirs(args.dir, exist_ok=True)
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    entries = []
    for title, style in TRACKS:
        q = urllib.parse.quote(title)
        url = f"https://incompetech.com/music/royalty-free/mp3-royaltyfree/{q}.mp3"
        path = os.path.join(args.dir, title + ".mp3")
        if not os.path.exists(path) or os.path.getsize(path) < 100_000:
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (SonicSphere corpus fetch)"})
            with urllib.request.urlopen(req, timeout=120) as r, open(path, "wb") as f:
                f.write(r.read())
        entries.append({
            "title": title, "style": style, "url": url, "file": title + ".mp3",
            "bytes": os.path.getsize(path), "sha256": sha256(path),
            "author": "Kevin MacLeod", "licence": "CC BY 4.0", "attribution": "Kevin MacLeod (incompetech.com), Licensed under Creative Commons: By Attribution 4.0 License, http://creativecommons.org/licenses/by/4.0/",
        })
        print("OK", title, entries[-1]["bytes"], entries[-1]["sha256"][:12], flush=True)
    manifest = {
        "version": "v0.16.0-alpha01", "source": "https://incompetech.com/music/royalty-free/",
        "licence": "CC BY 4.0 (Kevin MacLeod)", "note": "Audio files are not committed; this manifest makes the corpus reproducible. 3 windows of 10 s per track (20 %, 50 %, 80 %) = 60 clips.",
        "tracks": entries,
    }
    with open(args.out, "w") as f:
        json.dump(manifest, f, indent=2, ensure_ascii=False)
    print("WROTE", args.out)


if __name__ == "__main__":
    main()
