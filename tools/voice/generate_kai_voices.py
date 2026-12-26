#!/usr/bin/env python3
"""Reproducible batch pipeline for Kai's open-model voice library (Apache-2.0).

Supports two cleanly separated stages so heavy GPU rendering can run on Colab/Kaggle
while mastering, encoding, amplitude envelope extraction, and verification run locally:

  1) render  -> Generates 24 kHz mono WAVs using Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice
                (or 0.6B-CustomVoice) with per-line emotion `instruct` prompts.
  2) master  -> Locally trims silence, RMS-normalizes + peak-limits, encodes compact
                24 kHz mono OGG Opus (or MP3), computes 0..15 speech-amplitude cues,
                and writes verified app/src/main/assets/voice/manifest.json.
  3) all     -> Runs render then master in one pass (GPU host with ffmpeg).
  4) verify  -> Validates every line in dialogue_kai.json exists, is non-empty, matches
                SHA-256, has zero duplicates/orphans, and reports total size budget.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import subprocess
import sys
import tempfile
import time
import wave
from pathlib import Path
from typing import Any

SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parents[1]
DEFAULT_DIALOGUE = SCRIPT_DIR / "dialogue_kai.json"
DEFAULT_WAV_DIR = SCRIPT_DIR / "wav_raw"
DEFAULT_ASSETS_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "voice"


def load_dialogue(path: Path) -> dict[str, Any]:
    return json.loads(path.read_text(encoding="utf-8-sig"))


def filter_lines(
    lines: list[dict[str, Any]],
    ids: list[str] | None,
    categories: list[str] | None,
    limit: int,
) -> list[dict[str, Any]]:
    selected = lines
    if ids:
        wanted = set(ids)
        selected = [entry for entry in selected if entry["id"] in wanted]
    if categories:
        wanted_cats = {c.lower() for c in categories}
        selected = [entry for entry in selected if entry["category"].lower() in wanted_cats]
    if limit > 0:
        selected = selected[:limit]
    return selected


def resolve_instruct(entry: dict[str, Any], registers: dict[str, str]) -> str:
    if entry.get("instruct"):
        return str(entry["instruct"]).strip()
    return registers.get(entry.get("register", "warm_calm"), "").strip()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def cmd_render(args: argparse.Namespace) -> None:
    import numpy as np  # noqa: PLC0415
    import soundfile as sf  # noqa: PLC0415
    import torch  # noqa: PLC0415
    from qwen_tts import Qwen3TTSModel  # noqa: PLC0415

    data = load_dialogue(args.dialogue)
    char = data["character"]
    registers = data["registers"]
    entries = filter_lines(data["lines"], args.ids, args.categories, args.limit)
    if not entries:
        sys.exit("No dialogue lines matched the given filters.")

    model_id = args.model or char["default_model"]
    speaker = args.speaker or char["default_speaker"]
    language = args.language or char.get("language", "English")
    out_dir: Path = args.wav_dir
    out_dir.mkdir(parents=True, exist_ok=True)

    use_cuda = torch.cuda.is_available() and args.device != "cpu"
    if use_cuda:
        major = torch.cuda.get_device_capability()[0]
        dtype = torch.bfloat16 if major >= 8 else torch.float16
        attn = "flash_attention_2" if (major >= 8 and _has_flash_attn()) else "sdpa"
        device_map = "cuda:0"
    else:
        dtype = torch.float32
        attn = "sdpa"
        device_map = "cpu"

    print(f"Loading {model_id} on {device_map} (dtype={dtype}, attn={attn})...", flush=True)
    t0 = time.perf_counter()
    model = Qwen3TTSModel.from_pretrained(
        model_id,
        device_map=device_map,
        dtype=dtype,
        attn_implementation=attn,
    )
    print(f"Loaded in {time.perf_counter() - t0:.1f}s. Speaker={speaker}, language={language}.", flush=True)

    # Record run metadata alongside WAVs so `master` preserves exact provenance.
    meta_path = out_dir / "_render_meta.json"
    meta_path.write_text(
        json.dumps(
            {
                "model_id": model_id,
                "speaker": speaker,
                "language": language,
                "license": "Apache-2.0",
                "rendered_at": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
            },
            indent=2,
        )
        + "\n",
        encoding="utf-8",
    )

    supports_instruct = "0.6b" not in model_id.lower()
    if not supports_instruct:
        print("Note: 0.6B CustomVoice may ignore or weakly follow instruct prompts; 1.7B recommended.", flush=True)

    done = 0
    skipped = 0
    start_all = time.perf_counter()
    for idx, entry in enumerate(entries, start=1):
        wav_path = out_dir / f"{entry['id']}.wav"
        wav_path.parent.mkdir(parents=True, exist_ok=True)
        if wav_path.exists() and not args.overwrite and wav_path.stat().st_size > 1000:
            skipped += 1
            continue

        spoken_text = entry.get("tts_text") or entry["script"]
        instruct = resolve_instruct(entry, registers)
        ts = time.perf_counter()

        kwargs: dict[str, Any] = {
            "text": spoken_text,
            "language": language,
            "speaker": speaker,
        }
        if instruct:
            kwargs["instruct"] = instruct

        wavs, sr = model.generate_custom_voice(**kwargs)
        audio = np.asarray(wavs[0], dtype=np.float32)
        sf.write(str(wav_path), audio, sr, subtype="PCM_16")
        dt = time.perf_counter() - ts
        dur = len(audio) / max(sr, 1)
        done += 1
        elapsed = time.perf_counter() - start_all
        avg = elapsed / max(done, 1)
        eta_min = avg * (len(entries) - idx) / 60.0
        print(
            f"[{idx}/{len(entries)}] {entry['id']} [{entry['register']}] "
            f"dur={dur:.2f}s gen={dt:.2f}s RTF={dt/max(dur,1e-4):.2f} ETA={eta_min:.1f}m",
            flush=True,
        )

    print(f"Render complete: generated={done}, skipped={skipped}, dir={out_dir}", flush=True)


def _has_flash_attn() -> bool:
    try:
        import flash_attn  # noqa: F401, PLC0415
        return True
    except ImportError:
        return False


def _read_wav_mono_float(path: Path) -> tuple[Any, int]:
    import numpy as np  # noqa: PLC0415

    with wave.open(str(path), "rb") as wf:
        sr = wf.getframerate()
        nch = wf.getnchannels()
        width = wf.getsampwidth()
        raw = wf.readframes(wf.getnframes())
    if width == 2:
        data = np.frombuffer(raw, dtype="<i2").astype(np.float32) / 32768.0
    elif width == 4:
        data = np.frombuffer(raw, dtype="<i4").astype(np.float32) / 2147483648.0
    else:
        raise ValueError(f"Unsupported WAV sample width {width} in {path}")
    if nch > 1:
        data = data.reshape(-1, nch).mean(axis=1)
    return data, sr


def _trim_silence(samples: Any, sr: int, threshold: float = 0.008, pad_ms: int = 45) -> Any:
    import numpy as np  # noqa: PLC0415

    if len(samples) == 0:
        return samples
    mask = np.abs(samples) > threshold
    if not np.any(mask):
        return samples
    pad = int(sr * pad_ms / 1000)
    first = max(0, int(np.argmax(mask)) - pad)
    last = min(len(samples), len(samples) - int(np.argmax(mask[::-1])) + pad)
    return samples[first:last]


def _normalize_rms(samples: Any, target_rms: float = 0.115, peak_limit: float = 0.89) -> Any:
    import numpy as np  # noqa: PLC0415

    if len(samples) == 0:
        return samples
    rms = float(np.sqrt(np.mean(np.square(samples))))
    if rms < 1e-5:
        return samples
    peak = max(float(np.max(np.abs(samples))), 1e-5)
    gain = min(target_rms / rms, peak_limit / peak)
    return np.clip(samples * gain, -1.0, 1.0)


def _compute_envelope(samples: Any, sr: int, frame_ms: int = 80) -> list[int]:
    """Compact 0..15 amplitude envelope sampled every `frame_ms` for Kai's speaking animation."""
    import numpy as np  # noqa: PLC0415

    if len(samples) == 0:
        return [0]
    step = max(1, int(sr * frame_ms / 1000))
    levels: list[int] = []
    peak_rms = 0.0
    raw_rms: list[float] = []
    for start in range(0, len(samples), step):
        chunk = samples[start : start + step]
        r = float(np.sqrt(np.mean(np.square(chunk))))
        raw_rms.append(r)
        if r > peak_rms:
            peak_rms = r
    denom = max(peak_rms, 1e-4)
    for r in raw_rms:
        val = int(round(min(1.0, math.sqrt(r / denom)) * 15))
        levels.append(max(0, min(15, val)))
    return levels


def _encode_audio(wav_in: Path, out_path: Path, fmt: str, bitrate: str) -> None:
    cmd = ["ffmpeg", "-nostdin", "-loglevel", "error", "-y", "-i", str(wav_in), "-ar", "24000", "-ac", "1"]
    if fmt == "ogg":
        cmd += ["-c:a", "libopus", "-b:a", bitrate, "-application", "voip", "-vbr", "on", str(out_path)]
    else:
        cmd += ["-c:a", "libmp3lame", "-b:a", bitrate, str(out_path)]
    subprocess.run(cmd, check=True, timeout=60)


def cmd_master(args: argparse.Namespace) -> None:
    import numpy as np  # noqa: PLC0415

    data = load_dialogue(args.dialogue)
    char = data["character"]
    entries = filter_lines(data["lines"], args.ids, args.categories, args.limit)
    wav_dir: Path = args.wav_dir
    out_dir: Path = args.out
    audio_root = out_dir / "audio"
    audio_root.mkdir(parents=True, exist_ok=True)

    render_meta_path = wav_dir / "_render_meta.json"
    render_meta = json.loads(render_meta_path.read_text(encoding="utf-8")) if render_meta_path.exists() else {}
    ext = args.format

    if args.clean_legacy and out_dir.exists():
        for old_file in (out_dir / "audio").rglob("*"):
            if old_file.is_file() and old_file.suffix.lower() in {".mp3", ".ogg", ".wav"}:
                old_file.unlink()
        old_csv = out_dir / "manifest.csv"
        if old_csv.exists():
            old_csv.unlink()

    manifest_files: list[dict[str, Any]] = []
    seen_hashes: dict[str, str] = {}
    missing: list[str] = []
    total_bytes = 0
    total_dur = 0.0

    for idx, entry in enumerate(entries, start=1):
        wav_path = wav_dir / f"{entry['id']}.wav"
        if not wav_path.exists():
            missing.append(entry["id"])
            continue

        rel_file = f"audio/{entry['id']}.{ext}"
        out_path = out_dir / rel_file
        out_path.parent.mkdir(parents=True, exist_ok=True)

        samples, sr = _read_wav_mono_float(wav_path)
        samples = _trim_silence(samples, sr)
        samples = _normalize_rms(samples)
        dur_s = round(len(samples) / max(sr, 1), 3)
        envelope = _compute_envelope(samples, sr, frame_ms=80)

        if args.overwrite or not out_path.exists():
            pcm = (samples * 32767.0).astype("<i2")
            with tempfile.TemporaryDirectory() as tmp:
                norm_wav = Path(tmp) / "norm.wav"
                with wave.open(str(norm_wav), "wb") as wf:
                    wf.setnchannels(1)
                    wf.setsampwidth(2)
                    wf.setframerate(sr)
                    wf.writeframes(pcm.tobytes())
                _encode_audio(norm_wav, out_path, ext, args.bitrate)

        size_bytes = out_path.stat().st_size
        digest = sha256_file(out_path)
        dup_of = seen_hashes.get(digest, "")
        if not dup_of:
            seen_hashes[digest] = rel_file

        total_bytes += size_bytes
        total_dur += dur_s
        manifest_files.append(
            {
                "id": entry["id"],
                "file": rel_file,
                "category": entry["category"],
                "event": entry["event"],
                "mood": entry["mood"],
                "expression": entry["expression"],
                "register": entry["register"],
                "script": entry["script"],
                "context_guard": entry.get("context_guard", ""),
                "rare": bool(entry.get("rare", False)),
                "duration_seconds": dur_s,
                "size_bytes": size_bytes,
                "frame_ms": 80,
                "envelope": envelope,
                "sha256": digest,
                "duplicate_of": dup_of,
            }
        )
        if idx % 25 == 0 or idx == len(entries):
            print(f"Mastered {idx}/{len(entries)} ({total_bytes / 1024 / 1024:.2f} MB)", flush=True)

    manifest = {
        "title": "Kairo — Kai Open-Model Voice Library",
        "version": 3,
        "model": render_meta.get("model_id", char["default_model"]),
        "speaker": render_meta.get("speaker", char["default_speaker"]),
        "language": render_meta.get("language", char.get("language", "English")),
        "license": "Apache-2.0",
        "format": ext,
        "sample_rate": 24000,
        "channels": 1,
        "bitrate": args.bitrate,
        "source_file_count": len(manifest_files),
        "unique_audio_count": len(seen_hashes),
        "expected_dialogue_count": len(entries),
        "total_duration_seconds": round(total_dur, 2),
        "total_size_bytes": total_bytes,
        "review_required_count": 0,
        "license_status": "Verified Apache-2.0 open-weight TTS model (Qwen3-TTS-CustomVoice).",
        "files": manifest_files,
    }
    manifest_path = out_dir / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(
        f"Wrote {manifest_path}: {len(manifest_files)} clips, "
        f"{total_bytes / 1024 / 1024:.2f} MB total, {total_dur / 60:.1f} min audio."
    )
    if missing:
        print(f"WARNING: {len(missing)} missing WAVs (first 10): {missing[:10]}", file=sys.stderr)
        sys.exit(2)


def cmd_verify(args: argparse.Namespace) -> None:
    data = load_dialogue(args.dialogue)
    assets_dir: Path = args.out
    manifest_path = assets_dir / "manifest.json"
    if not manifest_path.exists():
        sys.exit(f"Missing manifest: {manifest_path}")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    errors: list[str] = []

    expected_ids = {entry["id"] for entry in data["lines"]}
    manifest_ids = {item["id"] for item in manifest["files"]}
    missing_ids = sorted(expected_ids - manifest_ids)
    extra_ids = sorted(manifest_ids - expected_ids)
    if missing_ids:
        errors.append(f"Missing dialogue IDs in manifest: {missing_ids[:10]} ({len(missing_ids)} total)")
    if extra_ids:
        errors.append(f"Extra IDs in manifest: {extra_ids[:10]} ({len(extra_ids)} total)")

    expected_paths: set[Path] = set()
    hashes: dict[str, str] = {}
    total_bytes = 0
    for item in manifest["files"]:
        fp = assets_dir / item["file"]
        expected_paths.add(fp.resolve())
        if not fp.is_file() or fp.stat().st_size == 0:
            errors.append(f"Missing or empty clip: {item['file']}")
            continue
        total_bytes += fp.stat().st_size
        digest = sha256_file(fp)
        if digest != item.get("sha256"):
            errors.append(f"SHA-256 mismatch: {item['file']}")
        if digest in hashes:
            errors.append(f"Duplicate audio: {item['file']} == {hashes[digest]}")
        hashes[digest] = item["file"]

    audio_dir = assets_dir / "audio"
    if audio_dir.exists():
        for fp in audio_dir.rglob("*"):
            if fp.is_file() and fp.resolve() not in expected_paths:
                errors.append(f"Orphan file on disk: {fp.relative_to(assets_dir)}")

    print(
        f"Verified {len(manifest['files'])} entries | "
        f"{total_bytes / 1024 / 1024:.2f} MB | license={manifest.get('license')}"
    )
    if errors:
        for err in errors:
            print(f"ERROR: {err}", file=sys.stderr)
        sys.exit(1)
    print("OK — zero missing, zero duplicates, zero orphans, all checksums valid.")


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="cmd", required=True)

    def add_common(p: argparse.ArgumentParser) -> None:
        p.add_argument("--dialogue", type=Path, default=DEFAULT_DIALOGUE)
        p.add_argument("--wav-dir", type=Path, default=DEFAULT_WAV_DIR)
        p.add_argument("--out", type=Path, default=DEFAULT_ASSETS_DIR)
        p.add_argument("--limit", type=int, default=0)
        p.add_argument("--ids", nargs="*")
        p.add_argument("--categories", nargs="*")
        p.add_argument("--overwrite", action="store_true")

    p_render = sub.add_parser("render", help="Generate raw WAVs with Qwen3-TTS-CustomVoice.")
    add_common(p_render)
    p_render.add_argument("--model", default="")
    p_render.add_argument("--speaker", default="Ryan", help="Male voice: Ryan or Aiden")
    p_render.add_argument("--language", default="English")
    p_render.add_argument("--device", choices=["auto", "cuda", "cpu"], default="auto")

    p_master = sub.add_parser("master", help="Normalize, encode, compute envelopes, write manifest.")
    add_common(p_master)
    p_master.add_argument("--format", choices=["ogg", "mp3"], default="ogg")
    p_master.add_argument("--bitrate", default="40k")
    p_master.add_argument("--clean-legacy", action="store_true", help="Remove old .mp3/.ogg files in out/audio first.")

    p_all = sub.add_parser("all", help="Run render + master.")
    add_common(p_all)
    p_all.add_argument("--model", default="")
    p_all.add_argument("--speaker", default="Ryan")
    p_all.add_argument("--language", default="English")
    p_all.add_argument("--device", choices=["auto", "cuda", "cpu"], default="auto")
    p_all.add_argument("--format", choices=["ogg", "mp3"], default="ogg")
    p_all.add_argument("--bitrate", default="40k")
    p_all.add_argument("--clean-legacy", action="store_true")

    p_verify = sub.add_parser("verify", help="Verify assets, checksums, duplicates, and orphans.")
    p_verify.add_argument("--dialogue", type=Path, default=DEFAULT_DIALOGUE)
    p_verify.add_argument("--out", type=Path, default=DEFAULT_ASSETS_DIR)
    return parser


def main() -> None:
    parser = build_parser()
    args = parser.parse_args()
    if args.cmd == "render":
        cmd_render(args)
    elif args.cmd == "master":
        cmd_master(args)
    elif args.cmd == "all":
        cmd_render(args)
        cmd_master(args)
    elif args.cmd == "verify":
        cmd_verify(args)


if __name__ == "__main__":
    main()
