# Third-Party Asset Notices — Kairo 1.0.0

## 1. Space Mono Font (`app/src/main/res/font/space_mono_*.ttf`)
- **Copyright:** Colophon Foundry (Google Fonts / `google/fonts/ofl/spacemono`)
- **License:** SIL Open Font License (OFL) Version 1.1

## 2. Phosphor Icons (`app/src/main/res/drawable/ic_ph_*.xml`)
- **Icons included:** `house-simple`, `timer`, `clipboard-text`, `calendar-dots`, `gear-six`, `folder-simple` (Regular)
- **Source:** `https://github.com/phosphor-icons/core`
- **License:** MIT License (Copyright (c) 2020 Phosphor Icons)

## 3. React Bits Sound Lab Effects (`app/src/main/res/raw/sfx_*.wav`)
- **Effects included:** `Felt`, `Notch`, `Crest`, `Summit`, `Drawer`, `Advance`, `Dawn`, `Lantern`
- **Source:** `https://reactbits.dev/tools/sound-lab` (`DavidHDev/react-bits/public/r/SoundEngine-JS.json` + `Sound<Name>-JS.json`), exported via Chromium `OfflineAudioContext` at 48kHz stereo PCM WAV without modification or substitution.
- **License:** MIT + Commons Clause License Condition v1.0 (Copyright (c) 2026 David Haz). Permitted for bundling inside the Kairo application; standalone resale or redistribution as a sound pack is prohibited.

## 4. Bundled Kai Voice Library (`app/src/main/assets/voice/audio/**/*.ogg`)
- **Model:** `Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice` (speaker: `Ryan`, 228 clips, 24 kHz mono OGG Opus, 4.49 MB total)
- **Source:** `https://huggingface.co/Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice` (generated via `tools/voice/generate_kai_voices.py` and `tools/voice/dialogue_kai.json`)
- **License:** Apache License 2.0
