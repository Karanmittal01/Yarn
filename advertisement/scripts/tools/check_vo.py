"""Transcribes a mix and prints each recognized segment with its time (to check words and sync)."""
import sys
from faster_whisper import WhisperModel
m = WhisperModel("/root/.cache/huggingface/hub/models--Systran--faster-whisper-base.en/snapshots/3d3d5dee26484f91867d81cb899cfcf72b96be6c", device="cpu", compute_type="int8", cpu_threads=2)
import numpy as np, soundfile as sf
a, sr = sf.read(sys.argv[1], dtype="float32")
if a.ndim > 1: a = a.mean(1)
a = np.interp(np.arange(int(len(a) * 16000 / sr)) / 16000, np.arange(len(a)) / sr, a).astype(np.float32)
segs, _ = m.transcribe(a, language="en", vad_filter=True)
for s in segs: print(f"{s.start:7.2f}-{s.end:7.2f}  {s.text.strip()}")
