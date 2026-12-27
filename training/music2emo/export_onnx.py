#!/usr/bin/env python3
"""Export Music2Emo inference graphs to ONNX (PC tool, v0.15).

Two graphs are produced:
  * music2emo_head.onnx : Apache-2.0 head (MERT 1536-d embedding + 100 chord tokens + key
    token -> 56 mood logits + (valence, arousal) raw regression). Fixed chord length 100,
    exactly like upstream music2emo.py (`max_sequence_length = 100`).
  * mert_v1_95m_layers6_7.onnx (optional, --with-mert): mean over time of hidden states 6 and 7
    of m-a-p/MERT-v1-95M, concatenated to 1536-d. Dynamic sample length.
    WARNING: MERT weights are CC BY-NC 4.0 (non-commercial). This graph is a research artefact
    and must NOT be embedded in a distributed Apache-2.0 APK.

Tested with: Python 3.12, torch 2.3.1+cpu, torchaudio 2.3.1+cpu, transformers 4.44.0,
onnx 1.x, onnxruntime 1.x, Music2Emo commit c5f7984 (2026-12 clone).

Usage:
  python export_onnx.py --music2emo-dir /path/to/Music2Emotion --out-dir ./artifacts
  python export_onnx.py --music2emo-dir /path/to/Music2Emotion --out-dir ./artifacts --with-mert --calib-wav clip.wav
"""
import argparse
import hashlib
import json
import os
import sys
import time

import numpy as np
import torch
import torch.nn as nn


def sha256(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


class HeadWrap(nn.Module):
    """Thin wrapper: dict-free forward so ONNX tracing/scripting stays possible."""

    def __init__(self, m: nn.Module):
        super().__init__()
        self.m = m

    def forward(self, x_mert, x_chord_root, x_chord_attr, x_key):
        cls, reg = self.m({"x_mert": x_mert, "x_chord_root": x_chord_root,
                           "x_chord_attr": x_chord_attr, "x_key": x_key})
        return cls, reg


def export_head(m2e_dir: str, out_dir: str) -> dict:
    sys.path.insert(0, m2e_dir)
    from model.linear_mt_attn_ck import FeedforwardModelMTAttnCK

    m = FeedforwardModelMTAttnCK(input_size=768 * 2, output_size_classification=56, output_size_regression=2)
    ck = torch.load(os.path.join(m2e_dir, "saved_models/J_all.ckpt"), map_location="cpu", weights_only=False)
    sd = {k.replace("model.", ""): v for k, v in ck["state_dict"].items()}
    keys = set(m.state_dict().keys())
    m.load_state_dict({k: v for k, v in sd.items() if k in keys})
    m.eval()

    torch.manual_seed(0)
    xm = torch.randn(1, 1536)
    cr = torch.randint(0, 14, (1, 100))
    ca = torch.randint(0, 14, (1, 100))
    xk = torch.randn(1, 1)
    w = HeadWrap(m).eval()
    with torch.no_grad():
        rc, rr = w(xm, cr, ca, xk)

    path = os.path.join(out_dir, "music2emo_head.onnx")
    torch.onnx.export(w, (xm, cr, ca, xk), path,
                      input_names=["x_mert", "x_chord_root", "x_chord_attr", "x_key"],
                      output_names=["mood_logits", "va_raw"], opset_version=17)

    import onnxruntime as ort
    sess = ort.InferenceSession(path, providers=["CPUExecutionProvider"])
    oc, orr = sess.run(None, {"x_mert": xm.numpy(), "x_chord_root": cr.numpy(),
                              "x_chord_attr": ca.numpy(), "x_key": xk.numpy()})
    t0 = time.time()
    for _ in range(10):
        sess.run(None, {"x_mert": xm.numpy(), "x_chord_root": cr.numpy(),
                        "x_chord_attr": ca.numpy(), "x_key": xk.numpy()})
    avg_ms = (time.time() - t0) * 100.0
    return {
        "file": "music2emo_head.onnx",
        "bytes": os.path.getsize(path),
        "sha256": sha256(path),
        "source": "amaai-lab/music2emo saved_models/J_all.ckpt (Apache-2.0)",
        "inputs": {"x_mert": [1, 1536], "x_chord_root": [1, 100], "x_chord_attr": [1, 100], "x_key": [1, 1]},
        "outputs": {"mood_logits": [1, 56], "va_raw": [1, 2]},
        "parity_max_abs_mood_logits": float(np.max(np.abs(rc.numpy() - oc))),
        "parity_max_abs_va_raw": float(np.max(np.abs(rr.numpy() - orr))),
        "pc_cpu_avg_ms_per_call": round(avg_ms, 3),
    }


def export_mert(out_dir: str, calib_wav: str | None) -> dict:
    from transformers import Wav2Vec2FeatureExtractor, AutoModel

    proc = Wav2Vec2FeatureExtractor.from_pretrained("m-a-p/MERT-v1-95M", trust_remote_code=True)
    base = AutoModel.from_pretrained("m-a-p/MERT-v1-95M", trust_remote_code=True).eval()

    class MertWrap(nn.Module):
        def __init__(self, b):
            super().__init__()
            self.b = b

        def forward(self, input_values):
            hs = self.b(input_values=input_values, output_hidden_states=True).hidden_states
            return torch.cat([hs[6].mean(dim=1), hs[7].mean(dim=1)], dim=1)

    mw = MertWrap(base).eval()
    if calib_wav is None:
        raise SystemExit("--with-mert needs --calib-wav (24 kHz mono wav) for tracing parity")
    import soundfile as sf
    x, sr = sf.read(calib_wav, dtype="float32")
    assert sr == 24000, f"expected 24000 Hz, got {sr}"
    inp = proc(x, sampling_rate=sr, return_tensors="pt")["input_values"]
    with torch.no_grad():
        emb = mw(inp)

    path = os.path.join(out_dir, "mert_v1_95m_layers6_7.onnx")
    torch.onnx.export(mw, (inp,), path, input_names=["input_values"], output_names=["embedding_1536"],
                      dynamic_axes={"input_values": {1: "samples"}}, opset_version=17)
    import onnxruntime as ort
    sess = ort.InferenceSession(path, providers=["CPUExecutionProvider"])
    t0 = time.time()
    onnx_emb = sess.run(None, {"input_values": inp.numpy()})[0]
    infer_s = time.time() - t0
    return {
        "file": "mert_v1_95m_layers6_7.onnx",
        "bytes": os.path.getsize(path),
        "sha256": sha256(path),
        "source": "m-a-p/MERT-v1-95M pytorch_model.bin (CC BY-NC 4.0, NOT redistributed in the APK)",
        "license_warning": "CC-BY-NC-4.0: research / non-commercial only; do not embed in the APK",
        "inputs": {"input_values": ["batch", "samples@24kHz"]},
        "outputs": {"embedding_1536": [1, 1536]},
        "parity_max_abs": float(np.max(np.abs(emb.numpy() - onnx_emb))),
        "pc_cpu_infer_s": round(infer_s, 3),
        "calib_clip_seconds": round(len(x) / sr, 2),
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--music2emo-dir", required=True)
    ap.add_argument("--out-dir", required=True)
    ap.add_argument("--with-mert", action="store_true")
    ap.add_argument("--calib-wav", default=None)
    args = ap.parse_args()
    os.makedirs(args.out_dir, exist_ok=True)
    manifest = {"head": export_head(args.music2emo_dir, args.out_dir)}
    if args.with_mert:
        manifest["mert"] = export_mert(args.out_dir, args.calib_wav)
    with open(os.path.join(args.out_dir, "manifest_generated.json"), "w") as f:
        json.dump(manifest, f, indent=2)
    print(json.dumps(manifest, indent=2))


if __name__ == "__main__":
    main()
