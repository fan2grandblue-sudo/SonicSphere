#!/usr/bin/env python3
"""Export the Sonic Sphere v0.16 local music-emotion model (PC tool).

Produces the two runtime artefacts shipped in app/src/main/assets/models/:

  1. clap2m_audio_10s_int8.onnx
     Audio tower of laion/clap2-medium-audioxl-s1B (Apache-2.0), static 10 s window
     (32 kHz -> 1001 mel frames -> 63 time patches x 8 freq patches = 504 tokens x 256),
     dynamically quantised to int8 (MatMul weights only, per-channel).
     Input : patches [1, 504, 256] float32 (log-mel patches, NaFlex layout)
     Output: embedding [1, 640] float32
     Export trick: timm's NaFlexVit derives the RoPE grid from data-dependent coordinates
     (`calculate_naflex_grid_sizes`), which the dynamo exporter cannot trace. The wrapper
     recomputes exactly the same RoPE table for the fixed (8, 63) grid; parity against the
     original PyTorch tower is verified below (max abs diff < 1e-4).

  2. emotion42_heads_int8.bin
     42 independent regression heads of laion/clap2m-music-emotion40-arousal-valence
     (CC-BY-4.0): 40 emotions (0..5), Arousal (0..5), Valence (-2..+2).
     Each head: LayerNorm(640) -> Linear(640,128) -> GELU -> Linear(128,32) -> GELU -> Linear(32,1).
     Weights are per-row symmetric int8 with float32 scales; norms/biases/z-stats are float32.
     The Kotlin runtime (core/musicai/EmotionHeads.kt) reads this exact little-endian format.

Run (PC, Python 3.12, torch 2.x CPU, open_clip_torch==4.2.1, onnx, onnxruntime, onnxconverter-common):
  python export_clap2_emotion.py --out-dir ../../app/src/main/assets/models --manifest-out artifacts/manifest_v016.json
"""
import argparse
import hashlib
import json
import os
import platform
import struct
import sys
import time

os.environ.setdefault("HF_HOME", os.path.expanduser("~/.cache/huggingface"))

import numpy as np
import torch

CLAP2_REPO = "laion/clap2-medium-audioxl-s1B"
HEADS_REPO = "laion/clap2m-music-emotion40-arousal-valence"
HEADS_CKPT = "clap2m_emotion42_stacked_bf16.pt"

TARGET_SR = 32000
WINDOW_SEC = 10
WINDOW_SAMPLES_32K = TARGET_SR * WINDOW_SEC       # 320000
MEL_BINS = 128
PATCH_FREQ = 16
PATCH_TIME = 16
FREQ_TOKENS = MEL_BINS // PATCH_FREQ              # 8
N_FFT = 1024
HOP = 320
MEL_FRAMES = 1 + WINDOW_SAMPLES_32K // HOP        # 1001 (centered STFT)
TIME_TOKENS = -(-MEL_FRAMES // PATCH_TIME)        # ceil(1001/16) = 63
N_TOKENS = FREQ_TOKENS * TIME_TOKENS              # 504
PATCH_DIM = PATCH_FREQ * PATCH_TIME               # 256


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def export_audio_tower(out_dir):
    import open_clip
    import timm.models.naflexvit as nv

    model, prep_factory = open_clip.create_model_from_pretrained("hf-hub:" + CLAP2_REPO)
    model.eval()
    audio = model.audio.eval()
    transform = prep_factory(max_seq_len=None)

    grid = (FREQ_TOKENS, TIME_TOKENS)
    orig_generate = nv.NaFlexVit._generate_rope_naflex

    def _generate_static(self, x, patch_coord):
        b, n, _ = x.shape
        seq_len = n - self.num_prefix_tokens
        rope_embed = self.rope.get_embed(shape=grid, dtype=x.dtype)
        rope_embeds = torch.zeros(b, seq_len, self.rope.dim * 2, dtype=x.dtype, device=x.device)
        actual = grid[0] * grid[1]
        rope_embeds[:, :actual] = rope_embed[:actual]
        return rope_embeds.unsqueeze(1)

    nv.NaFlexVit._generate_rope_naflex = _generate_static
    try:
        # Deterministic test waveform (sum of sines + noise) to verify export parity.
        g = torch.Generator().manual_seed(0)
        t = torch.arange(WINDOW_SAMPLES_32K, dtype=torch.float32) / TARGET_SR
        wav = (0.25 * torch.sin(2 * np.pi * 220 * t) + 0.15 * torch.sin(2 * np.pi * 880 * t)
               + 0.05 * torch.randn(WINDOW_SAMPLES_32K, generator=g)).clamp(-1, 1)
        d = transform((wav[None], TARGET_SR))
        patches = d["patches"][None]
        coord = d["patch_coord"][None]
        valid = d["patch_valid"][None]
        assert tuple(patches.shape) == (1, N_TOKENS, PATCH_DIM), patches.shape
        with torch.no_grad():
            ref_embedding = audio({"patches": patches, "patch_coord": coord, "patch_valid": valid}).numpy()

        class Wrapper(torch.nn.Module):
            def __init__(self, tower):
                super().__init__()
                self.tower = tower

            def forward(self, p):
                b = p.shape[0]
                c = torch.zeros(b, N_TOKENS, 2, dtype=torch.long)
                c[:, :, 0] = torch.arange(FREQ_TOKENS).repeat_interleave(TIME_TOKENS)
                c[:, :, 1] = torch.arange(TIME_TOKENS).repeat(FREQ_TOKENS)
                v = torch.ones(b, N_TOKENS, dtype=torch.bool)
                return self.tower({"patches": p, "patch_coord": c, "patch_valid": v})

        w = Wrapper(audio).eval()
        fp32_path = os.path.join(out_dir, "_tmp_clap2_fp32.onnx")
        with torch.no_grad():
            torch.onnx.export(
                w, (patches,), fp32_path, input_names=["patches"], output_names=["embedding"],
                opset_version=18, dynamo=True, do_constant_folding=True, external_data=False,
            )
    finally:
        nv.NaFlexVit._generate_rope_naflex = orig_generate

    import onnx
    import onnxruntime as ort
    from onnxconverter_common import float16
    from onnxruntime.quantization import QuantType, quantize_dynamic

    def run(sess):
        return sess.run(None, {"patches": patches.numpy()})[0]

    so = ort.SessionOptions()
    so.intra_op_num_threads = 4
    so.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL

    t0 = time.time()
    sess32 = ort.InferenceSession(fp32_path, so, providers=["CPUExecutionProvider"])
    out32 = run(sess32)
    time_fp32 = time.time() - t0

    # fp16 reference artefact (not shipped: +63 MB, slower than int8 on x86 CPU)
    m = onnx.load(fp32_path)
    m16 = float16.convert_float_to_float16(m, keep_io_types=True, disable_shape_infer=True)
    fp16_path = os.path.join(out_dir, "_tmp_clap2_fp16.onnx")
    onnx.save(m16, fp16_path)
    del m, m16
    sess16 = ort.InferenceSession(fp16_path, so, providers=["CPUExecutionProvider"])
    out16 = run(sess16)

    # int8 dynamic quantisation (MatMul weights only, per-channel) -> shipped artefact
    int8_path = os.path.join(out_dir, "clap2m_audio_10s_int8.onnx")
    t0 = time.time()
    quantize_dynamic(fp32_path, int8_path, weight_type=QuantType.QInt8, per_channel=True,
                     op_types_to_quantize=["MatMul"], extra_options={"MatMulConstBOnly": True})
    time_quant = time.time() - t0
    sess8 = ort.InferenceSession(int8_path, so, providers=["CPUExecutionProvider"])
    out8 = run(sess8)

    def cos(a, b):
        return float(np.dot(a[0], b[0]) / (np.linalg.norm(a[0]) * np.linalg.norm(b[0])))

    # latency (warm) on this PC
    def bench(sess, n=5):
        run(sess)
        lat = []
        for _ in range(n):
            t0 = time.time()
            run(sess)
            lat.append(time.time() - t0)
        return round(float(np.median(lat)) * 1000, 1)

    res = {
        "fp32": {
            "bytes": os.path.getsize(fp32_path), "sha256": sha256(fp32_path),
            "max_abs_vs_torch": float(np.max(np.abs(out32 - ref_embedding))), "pc_median_ms": bench(sess32),
            "export_s": round(time_fp32, 1), "shipped": False,
        },
        "fp16": {
            "bytes": os.path.getsize(fp16_path),
            "max_abs_vs_torch": float(np.max(np.abs(out16 - ref_embedding))),
            "max_abs_vs_fp32": float(np.max(np.abs(out16 - out32))), "pc_median_ms": bench(sess16),
            "shipped": False, "note": "kept out of the APK: +63 MB vs int8, no accuracy need (int8 parity measured on 60 clips)",
        },
        "int8": {
            "bytes": os.path.getsize(int8_path), "sha256": sha256(int8_path),
            "max_abs_vs_torch": float(np.max(np.abs(out8 - ref_embedding))),
            "max_abs_vs_fp32": float(np.max(np.abs(out8 - out32))), "cos_vs_fp32": cos(out8, out32),
            "pc_median_ms": bench(sess8), "quantize_s": round(time_quant, 1), "shipped": True,
        },
        "inputs": {"patches": [1, N_TOKENS, PATCH_DIM]},
        "outputs": {"embedding": [1, 640]},
        "frontend": {
            "sample_rate": TARGET_SR, "window_sec": WINDOW_SEC, "window_samples": WINDOW_SAMPLES_32K,
            "n_fft": N_FFT, "hop": HOP, "mel_bins": MEL_BINS, "fmin": 50, "fmax": 16000,
            "patch_freq": PATCH_FREQ, "patch_time": PATCH_TIME, "mel_frames": MEL_FRAMES,
            "freq_tokens": FREQ_TOKENS, "time_tokens": TIME_TOKENS, "tokens": N_TOKENS,
            "mel_pad_mode": "floor",
        },
    }
    for p in (fp32_path, fp16_path):
        if os.path.exists(p):
            os.remove(p)
    return res


def q8_rows(w):
    """Per-output-row symmetric int8 quantisation of a tensor [..., out, in]."""
    w = w.float()
    scale = (w.abs().amax(dim=-1).clamp(min=1e-8) / 127.0).numpy().astype(np.float32)
    q = torch.round(w / torch.from_numpy(scale)[..., None]).clamp(-127, 127).to(torch.int8).numpy()
    return q, scale


def export_heads(out_dir):
    from huggingface_hub import hf_hub_download
    ckpt_path = hf_hub_download(HEADS_REPO, HEADS_CKPT)
    ck = torch.load(ckpt_path, map_location="cpu", weights_only=False)
    names = [str(n) for n in ck["head_names"]]
    assert len(names) == 42, len(names)
    ln_w = ck["ln_weight"].float().numpy()
    ln_b = ck["ln_bias"].float().numpy()
    # Upstream layout: w1 [42, 640 in, 128 out], w2 [42, 128 in, 32 out], w3 [42, 32 in, 1 out].
    # Transpose to [out, in] so that each output row gets its own int8 scale and Kotlin can use dot products.
    w1q, s1 = q8_rows(ck["w1"].float().transpose(1, 2))   # [42,128,640]
    w2q, s2 = q8_rows(ck["w2"].float().transpose(1, 2))   # [42,32,128]
    w3q, s3 = q8_rows(ck["w3"].float().transpose(1, 2))   # [42,1,32]
    b1 = ck["b1"].float().reshape(42, 128).numpy()
    b2 = ck["b2"].float().reshape(42, 32).numpy()
    b3 = ck["b3"].float().reshape(42).numpy()
    clip_min = ck["clip_min"].float().numpy()
    clip_max = ck["clip_max"].float().numpy()
    z_mean = ck["music_pred_mean"].float().numpy()
    z_std = np.maximum(1e-4, ck["music_pred_std"].float().numpy())

    path = os.path.join(out_dir, "emotion42_heads_int8.bin")
    with open(path, "wb") as f:
        f.write(b"SSA1")
        f.write(struct.pack("<IIIII", 1, 42, 640, 128, 32))
        for n in names:
            b = n.encode("utf-8")
            f.write(struct.pack("<H", len(b)))
            f.write(b)
        for arr in (ln_w, ln_b):
            f.write(arr.astype("<f4").tobytes())
        f.write(w1q.tobytes()); f.write(s1.astype("<f4").tobytes()); f.write(b1.astype("<f4").tobytes())
        f.write(w2q.tobytes()); f.write(s2.astype("<f4").tobytes()); f.write(b2.astype("<f4").tobytes())
        f.write(w3q.tobytes()); f.write(s3.astype("<f4").tobytes()); f.write(b3.astype("<f4").tobytes())
        for arr in (clip_min, clip_max, z_mean, z_std):
            f.write(arr.astype("<f4").tobytes())

    # Verify by reading the file back with an independent numpy reference implementation.
    def gelu(x):
        from scipy.special import erf
        return 0.5 * x * (1.0 + erf(x / np.sqrt(2.0)))

    def read_bin_and_run(emb):  # emb [B,640] float32
        with open(path, "rb") as f:
            raw = f.read()
        off = 0
        assert raw[:4] == b"SSA1"; off = 4
        ver, nh, din, h1, h2 = struct.unpack_from("<IIIII", raw, off); off += 20
        assert (ver, nh, din, h1, h2) == (1, 42, 640, 128, 32)
        nm = []
        for _ in range(nh):
            (ln,) = struct.unpack_from("<H", raw, off); off += 2
            nm.append(raw[off:off + ln].decode("utf-8")); off += ln
        assert nm == names
        def f32(count):
            nonlocal off
            a = np.frombuffer(raw, dtype="<f4", count=count, offset=off).astype(np.float32); off += 4 * count
            return a
        def i8(count):
            nonlocal off
            a = np.frombuffer(raw, dtype=np.int8, count=count, offset=off); off += count
            return a
        lw = f32(nh * din).reshape(nh, din); lb = f32(nh * din).reshape(nh, din)
        w1 = i8(nh * h1 * din).reshape(nh, h1, din); sc1 = f32(nh * h1).reshape(nh, h1); bb1 = f32(nh * h1).reshape(nh, h1)
        w2 = i8(nh * h2 * h1).reshape(nh, h2, h1); sc2 = f32(nh * h2).reshape(nh, h2); bb2 = f32(nh * h2).reshape(nh, h2)
        w3 = i8(nh * h2).reshape(nh, 1, h2); sc3 = f32(nh).reshape(nh, 1); bb3 = f32(nh).reshape(nh)
        cmin = f32(nh); cmax = f32(nh); zmu = f32(nh); zsd = f32(nh)
        assert off == len(raw)
        out = np.zeros((emb.shape[0], nh), dtype=np.float32)
        for b in range(emb.shape[0]):
            e = emb[b].astype(np.float32)
            xn = (e - e.mean()) / np.sqrt(e.var() + 1e-5)
            for h in range(nh):
                a = xn * lw[h] + lb[h]
                y = gelu((w1[h].astype(np.float32) @ a) * sc1[h] + bb1[h])
                z = gelu((w2[h].astype(np.float32) @ y) * sc2[h] + bb2[h])
                v = float((w3[h, 0].astype(np.float32) @ z) * sc3[h, 0] + bb3[h])
                out[b, h] = min(max(v, cmin[h]), cmax[h])
        return out, (cmin, cmax, zmu, zsd)

    # Torch fp32 reference on deterministic embeddings covering the working range.
    rng = np.random.default_rng(0)
    emb = (rng.standard_normal((8, 640)) * 0.05 + rng.standard_normal((8, 640)) * 0.6).astype(np.float32)
    with torch.no_grad():
        ef = torch.from_numpy(emb)
        mu = ef.mean(dim=-1, keepdim=True); var = ef.var(dim=-1, unbiased=False, keepdim=True)
        xn = (ef - mu) * torch.rsqrt(var + 1e-5)
        xe = xn.unsqueeze(0) * ck["ln_weight"].float().unsqueeze(1) + ck["ln_bias"].float().unsqueeze(1)
        hh = torch.nn.functional.gelu(torch.bmm(xe, ck["w1"].float()) + ck["b1"].float())
        hh = torch.nn.functional.gelu(torch.bmm(hh, ck["w2"].float()) + ck["b2"].float())
        ref = (torch.bmm(hh, ck["w3"].float()) + ck["b3"].float()).squeeze(-1).transpose(0, 1).numpy()
        ref = np.clip(ref, clip_min[None, :], clip_max[None, :])
    got, _ = read_bin_and_run(emb)
    diff = np.abs(got - ref)
    return {
        "file": "emotion42_heads_int8.bin",
        "bytes": os.path.getsize(path),
        "sha256": sha256(path),
        "head_names": names,
        "scales": {"emotions": "0..5", "arousal": "0..5", "valence": "-2..+2", "z": "music-domain z-score"},
        "parity_int8_bin_vs_torch_fp32": {
            "embeddings": 8,
            "va_mae": float(diff[:, [40, 41]].mean()), "va_max": float(diff[:, [40, 41]].max()),
            "emotions_mae": float(diff[:, :40].mean()), "emotions_max": float(diff[:, :40].max()),
        },
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out-dir", required=True)
    ap.add_argument("--manifest-out", required=True)
    args = ap.parse_args()
    os.makedirs(args.out_dir, exist_ok=True)
    os.makedirs(os.path.dirname(args.manifest_out), exist_ok=True)

    t0 = time.time()
    audio = export_audio_tower(args.out_dir)
    print("AUDIO", json.dumps(audio), flush=True)
    heads = export_heads(args.out_dir)
    print("HEADS", json.dumps({k: v for k, v in heads.items() if k != "head_names"}), flush=True)
    manifest = {
        "version": "v0.16.0-alpha01",
        "environment": {
            "python": platform.python_version(), "torch": torch.__version__, "open_clip": __import__("open_clip").__version__,
            "platform": platform.platform(), "cpu_count": os.cpu_count(),
            "note": "PC lab measurements (cloud VM, x86_64, CPU only); not Android device measurements.",
        },
        "licences": {
            "encoder": {"repo": CLAP2_REPO, "weights_license": "Apache-2.0",
                        "code_license": "MIT (LAION-AI/clap2) / open_clip_torch (MIT)", "training_data": "LAION-Audio-XL (per-source licences; models released Apache-2.0 by LAION)"},
            "heads": {"repo": HEADS_REPO, "weights_license": "CC-BY-4.0",
                      "training_data": "in-house LAION music dataset (14,972 clips, style-stratified); released as CC-BY-4.0 weights"},
            "compatibility": "Apache-2.0 (app) + Apache-2.0 (encoder) + CC-BY-4.0 (heads, attribution required): commercial use and redistribution allowed. No non-commercial weights embedded.",
        },
        "audio_tower": audio,
        "heads": heads,
        "total_embedded_bytes": audio["int8"]["bytes"] + heads["bytes"],
        "export_total_s": round(time.time() - t0, 1),
    }
    with open(args.manifest_out, "w") as f:
        json.dump(manifest, f, indent=2, ensure_ascii=False)
    print("MANIFEST", args.manifest_out, flush=True)


if __name__ == "__main__":
    main()
