import os, time, json, glob
os.environ.setdefault("HF_HOME", os.path.expanduser("~/.cache/huggingface"))
import numpy as np, soundfile as sf, librosa, torch, open_clip, onnxruntime as ort
from huggingface_hub import hf_hub_download

model, prep_factory = open_clip.create_model_from_pretrained("hf-hub:laion/clap2-medium-audioxl-s1B")
transform = prep_factory(max_seq_len=None)
ck = torch.load(hf_hub_download("laion/clap2m-music-emotion40-arousal-valence", "clap2m_emotion42_stacked_bf16.pt"), map_location="cpu", weights_only=False)
names = list(ck["head_names"])

def heads(emb):  # emb [B,640] float32 numpy
    ef = torch.from_numpy(emb.astype(np.float32))
    mu = ef.mean(dim=-1, keepdim=True); var = ef.var(dim=-1, unbiased=False, keepdim=True)
    xn = (ef-mu)*torch.rsqrt(var+1e-5)
    xe = xn.unsqueeze(0)*ck["ln_weight"].float().unsqueeze(1)+ck["ln_bias"].float().unsqueeze(1)
    h=torch.nn.functional.gelu(torch.bmm(xe, ck["w1"].float())+ck["b1"].float())
    h=torch.nn.functional.gelu(torch.bmm(h, ck["w2"].float())+ck["b2"].float())
    raw=(torch.bmm(h, ck["w3"].float())+ck["b3"].float()).squeeze(-1).transpose(0,1).float().numpy()
    return np.clip(raw, ck["clip_min"].float().numpy()[None,:], ck["clip_max"].float().numpy()[None,:])

def windows(path):
    x, sr = sf.read(path, dtype="float32", always_2d=True)
    x = x.mean(axis=1)
    if sr != 32000:
        x = librosa.resample(x, orig_sr=sr, target_sr=32000, res_type="soxr_hq")
    n = len(x); win = 320000
    if n <= win:
        segs = [np.pad(x, (0, win-n))[:win]]
    else:
        starts = [int(p*(n-win)) for p in (0.2, 0.5, 0.8)]
        segs = [x[s:s+win] for s in starts]
    out = []
    for s in segs:
        seg = torch.from_numpy(s.astype(np.float32))
        d = transform((seg[None], 32000))
        out.append(d["patches"].numpy()[None].astype(np.float32))
    return out

T0=time.time()
files = sorted(glob.glob("/tmp/corpus/mp3/*.mp3"))
clips = []
for f in files:
    for k, p in enumerate(windows(f)):
        clips.append((os.path.basename(f), k, p))
print("clips", len(clips), "windows built in", round(time.time()-T0,1), flush=True)

so = ort.SessionOptions(); so.intra_op_num_threads = 4; so.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
res = {}
embs = {}
for tag, path in [("fp32", "/tmp/clap2work/clap2m_audio_10s.onnx"), ("fp16", "/tmp/clap2work/clap2m_audio_10s_fp16.onnx"), ("int8", "/tmp/clap2work/clap2m_audio_10s_int8.onnx")]:
    t0=time.time(); sess = ort.InferenceSession(path, so, providers=["CPUExecutionProvider"]); load_s = time.time()-t0
    E = []; lat = []
    for i,(fn,k,p) in enumerate(clips):
        t=time.time(); e = sess.run(None, {"patches": p})[0]; dt=time.time()-t
        E.append(e[0].astype(np.float32)); lat.append(dt)
    E = np.stack(E)
    embs[tag] = E
    lat = np.array(lat)
    res[tag] = {"load_s": round(load_s,2), "median_ms": round(float(np.median(lat))*1000,1), "p95_ms": round(float(np.percentile(lat,95))*1000,1), "max_ms": round(float(lat.max())*1000,1),
                "rss_mb": round(float(open('/proc/self/status').read().split('VmRSS:')[1].split()[0])/1024,1)}
    print(tag, res[tag], flush=True)

raw = {k: heads(embs[k]) for k in embs}
def cos(a,b): return float(np.dot(a,b)/(np.linalg.norm(a)*np.linalg.norm(b)+1e-12))
for tag in ("fp16","int8"):
    cs = [cos(embs["fp32"][i], embs[tag][i]) for i in range(len(clips))]
    dva = np.abs(raw[tag][:,[40,41]] - raw["fp32"][:,[40,41]])
    dall = np.abs(raw[tag][:,:40] - raw["fp32"][:,:40])
    res[tag].update({"emb_cos_min": round(min(cs),5), "emb_cos_mean": round(float(np.mean(cs)),5),
                     "va_mae": round(float(dva.mean()),4), "va_max": round(float(dva.max()),4),
                     "emo_mae": round(float(dall.mean()),4), "emo_max": round(float(dall.max()),4)})
    print(tag, "quality", res[tag], flush=True)

items = []
for i,(fn,k,p) in enumerate(clips):
    r = raw["fp32"][i]
    items.append({"track": fn, "window": k, "arousal": round(float(r[40]),3), "valence": round(float(r[41]),3),
                  "top_emotions": [(names[j], round(float(r[j]),2)) for j in np.argsort(r[:40])[::-1][:5]]})
out = {"corpus": len(files), "clips": len(clips), "models": res, "items": items, "head_names": names}
json.dump(out, open("/tmp/clap2work/eval_quant_results.json","w"), indent=1)
np.savez_compressed("/tmp/clap2work/ref_embs.npz", **{k: v for k,v in embs.items()})
print("DONE", flush=True)
