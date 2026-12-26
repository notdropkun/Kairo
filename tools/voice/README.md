# Kai Open-Model Voice Pipeline (`Qwen3-TTS-12Hz-1.7B-CustomVoice`, Apache-2.0)

Generates Kai's **228-line** expressive American/mid-Atlantic male voice library with per-line emotion `instruct` conditioning, then masters and encodes it locally into compact **24 kHz mono OGG Opus** (`~5–7 MB` total).

## Files
- `dialogue_kai.json` — 228 unique lines mapped to `KaiVoiceEvent`, `KairoMood`, `KaiExpression`, 6 emotion registers, Physics context guards, and rare Easter-egg taps.
- `generate_kai_voices.py` — reproducible CLI (`render`, `master`, `all`, `verify`).
- `Kairo_Kai_Voice_Colab.ipynb` — ready-to-run Google Colab / Kaggle T4 GPU notebook (zero strain on the 7.7 GB laptop).

## Steps (Option C — Colab / Kaggle GPU)
1. Open [Google Colab](https://colab.research.google.com/) and upload `tools/voice/Kairo_Kai_Voice_Colab.ipynb`.
2. Switch runtime to **T4 GPU** (`Runtime → Change runtime type → T4 GPU`).
3. Run cells 1–2 and upload `dialogue_kai.json` + `generate_kai_voices.py` from `tools/voice/`.
4. Run cell 3 to audition 5 emotion registers (`Ryan` default; flip `SPEAKER = 'Aiden'` if you want to compare).
5. Run cells 4–5 to render all 228 WAVs and download `kai_voice_wavs.zip`.
6. Drop `kai_voice_wavs.zip` into `C:\Users\Tesseract\Documents\Kairos\tools\voice\` and tell me it's ready.

## Local Mastering & Verification (run after dropping the zip)
```powershell
Expand-Archive -Path tools\voice\kai_voice_wavs.zip -DestinationPath tools\voice\wav_raw -Force
py -3.12 tools\voice\generate_kai_voices.py master --clean-legacy --format ogg --bitrate 40k
py -3.12 tools\voice\generate_kai_voices.py verify
```
