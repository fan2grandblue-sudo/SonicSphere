"""
Reproducible distillation skeleton: Music2Emo (teacher) -> compact student (TFLite).

STATUS: NOT EXECUTED. This script documents the intended pipeline. It requires a
GPU-equipped machine, ML libraries and licensed datasets. See docs/AI_TRAINING_REPORT_V013.md.

Dependencies (not installed in this project):
  pip install torch torchaudio librosa numpy onnx onnxruntime tensorflow datasets

Teacher:
  git clone https://github.com/AMAAI-Lab/Music2Emotion
  # download MERT v1-95M weights (CC BY-NC 4.0 - non-commercial; resolve license first)

Datasets (verify licenses before any commercial use):
  - DEAM, PMEmo (valence/arousal)
  - MTG-Jamendo (mood/theme tags)
  - EmoMusic

Pipeline:
  1. Load audio, resample to 16 kHz mono.
  2. Run teacher (Music2Emo) to get valence, arousal, energy, atmosphere logits.
  3. Train compact student (CNN/TCN, ~1-3M params) on mel spectrograms (1 s window).
  4. Quantize to INT8, convert to TFLite (LiteRT).
  5. Evaluate: correlation with teacher, latency on Pixel 6a, APK size, RAM/CPU.

This file is a documentation artifact. It has NOT been run and produces no model.
"""

import argparse


def main():
    parser = argparse.ArgumentParser(description="Distillation skeleton (not executed)")
    parser.add_argument("--teacher", required=True, help="Path to Music2Emo checkpoint")
    parser.add_argument("--data", required=True, help="Path to annotated dataset root")
    parser.add_argument("--out", required=True, help="Output directory for student model")
    args = parser.parse_args()
    raise NotImplementedError(
        "This skeleton is not implemented for execution in this environment. "
        "See docs/AI_TRAINING_REPORT_V013.md for missing elements."
    )


if __name__ == "__main__":
    main()
