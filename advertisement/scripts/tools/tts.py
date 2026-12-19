"""Speaks lines with Kokoro (free, offline). Usage: tts.py lines.json out_dir [speed]
lines.json: [{"id": "...", "say": "..."}]. Writes out_dir/<id>.wav (24 kHz mono) and durations.json."""
import json, os, sys
import numpy as np, soundfile as sf
from kokoro_onnx import Kokoro
VOICE = os.environ.get("VOICE", "hf_alpha")
LANG = os.environ.get("LANG_EN", "en-us")
lines = json.load(open(sys.argv[1])); out = sys.argv[2]; speed = float(sys.argv[3]) if len(sys.argv) > 3 else 1.0
os.makedirs(out, exist_ok=True)
k = Kokoro("/home/user/kokoro/kokoro-v1.0.onnx", "/home/user/kokoro/voices-v1.0.bin")
durs = {}
for ln in lines:
    path = os.path.join(out, ln["id"] + ".wav")
    clip, sr = k.create(ln["say"], voice=VOICE, speed=ln.get("speed", speed), lang=LANG)
    clip = np.asarray(clip, dtype=np.float32)
    loud = np.nonzero(np.abs(clip) > 0.01)[0]
    if len(loud): clip = clip[max(0, loud[0] - 240): loud[-1] + 2400]
    f = min(240, len(clip) // 4); clip[:f] *= np.linspace(0, 1, f); clip[-f:] *= np.linspace(1, 0, f)
    clip *= 0.1 / max(1e-6, float(np.sqrt(np.mean(clip ** 2))))
    clip = np.clip(clip, -0.98, 0.98)
    sf.write(path, clip, sr)
    durs[ln["id"]] = len(clip) / sr
    print(f'{ln["id"]:>6} {durs[ln["id"]]:5.2f}s  {ln["say"][:70]}', flush=True)
json.dump(durs, open(os.path.join(out, "durations.json"), "w"), indent=1)
