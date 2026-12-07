<div align="center">

<br />

<img src="app/src/main/res/drawable/ic_recruittape_app_icon_dark.png" alt="RecruitTape App Icon" width="88" />

# RecruitTape

**Private, local-first Android call & meeting recorder — instant transcripts, clickable timestamps, and structured AI notes with zero meeting bots.**

<p>
  <a href="../../releases"><img src="https://img.shields.io/badge/Android-7.0%2B_(API_24)-18191D?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+" /></a>
  <img src="https://img.shields.io/badge/Privacy-On--Device_First-18191D?style=flat-square" alt="On-Device First" />
  <img src="https://img.shields.io/badge/Stack-Kotlin_%2B_Compose-18191D?style=flat-square" alt="Kotlin and Jetpack Compose" />
</p>

<p>
  <a href="#preview">Preview</a> ·
  <a href="#features">Features</a> ·
  <a href="#ai-engines">AI Engines</a> ·
  <a href="#architecture--privacy">Architecture</a> ·
  <a href="#build--install">Build &amp; Install</a>
</p>

</div>

---

## Preview

<p align="center">
  <img src="docs/images/app-preview2.png" alt="RecruitTape Light Theme — Meetings, Studio Recorder, and Settings" width="100%" />
  <sub><em>Warm Studio Paper (Light Theme)</em></sub>
</p>

<p align="center">
  <img src="docs/images/app-preview.png" alt="RecruitTape Dark Theme — Meetings, Studio Recorder, and Settings" width="100%" />
  <sub><em>Smoked Carbon (Dark Theme)</em></sub>
</p>

---

## Features

- **Flexible Call & Meeting Capture:** Record **Speakerphone / Room** calls or capture **Zoom / Teams + Mic** directly on-device (`M4A` compact or lossless `WAV`), with reliable background foreground recording and live streaming captions.
- **Voice-Reactive Solve Orb:** Clean 3D dot-constellation audio visualizer paired with live timing, speech detection, and quick bookmarking.
- **Persistent Header Status:** Minimal floating header pills show live recording (`Rec · MM:SS`) or background transcription/summarization progress across tabs—tap to jump straight back.
- **Speaker Diarization & Fast Search:** Splits multi-speaker turns cleanly with tap-to-rename speaker tags, synchronized audio scrubbing, and full-text transcript search powered by SQLite `FTS4`.
- **Grounded Summaries & Templates:** Use **No Template** for natural conversation notes, pick built-in briefs (*Hiring Intake & Q&A Brief*, *Standard Meeting Notes*, *Q&A & Clarifications Only*), or create your own Markdown templates.
- **Clutter-Free Reading & Clean Copy:** Tap any end-of-bullet timestamp pill to jump straight to that moment in the audio, or tap **Copy** for clean plain text without Markdown symbols or timestamps.
- **Tailored Themes & Accents:** Switch between **Light**, **Dark**, or **System** themes, 6 accent colors (*Blood*, *Cobalt*, *Emerald*, *Yellow*, *Violet*, *Off White*), adaptive Light/Dark emblems, and adjustable reading scale.

---

## AI Engines

Mix and match **On-Device** and **Cloud BYO** independently for Voice (STT) and Summarization (LLM):

| Pipeline | On-Device Offline | Cloud BYO (Your Key) |
| :--- | :--- | :--- |
| **Voice (STT)** | NVIDIA Parakeet TDT `0.6B` (`Sherpa-ONNX`), Whisper `Base` / `Small` / `Medium` (`whisper.cpp`) | **OpenAI** (`whisper-1`), **Groq** (`whisper-large-v3-turbo`), or custom endpoint |
| **Summary (LLM)** | Gemma 2 `2B`, Llama 3.2 `3B`, Qwen 2.5 `3B`, Qwen 3.5 `4B` (`llama.cpp` GGUF Q4_K_M) | **OpenRouter** (live catalog + `free` filter), **OpenAI**, **Groq**, **Local Ollama** |
| **Safety & Fit** | `SHA-256` download verification, RAM fit advisor, auto `2K–8K` context sizing | Hardware-backed `AndroidKeyStore` encryption & HTTPS enforcement |

---

## Architecture & Privacy

- **UI:** 100% Kotlin, Jetpack Compose (Material 3), custom Canvas motion, edge-to-edge system insets.
- **Storage:** Room SQLite (`v5` with `Fts4` full-text search) + Jetpack DataStore (`allowBackup="false"`, zero cloud sync of recordings or transcripts).
- **Audio & Processing:** Foreground `AudioRecord` / `MediaProjection` capture, on-demand 16 kHz decoding with automatic scratch cleanup, and map-reduce summarization for long meetings.
- **Inference:** Native `arm64-v8a` / `x86_64` via Sherpa-ONNX & Llamatik (`llama.cpp` / `whisper.cpp`), plus streaming OkHttp SSE for Cloud BYO.

---

## Build & Install

Download the latest APK from **[Releases](../../releases)**, or build from source with Android Studio / Gradle (`JDK 11+`, `minSdk 24`, `targetSdk 36`):

```bash
git clone https://github.com/Samyk000/RecruitTape.git
cd RecruitTape

# Debug build
./gradlew :app:assembleDebug

# Unit & Robolectric tests
./gradlew :app:testDebugUnitTest
```

<sub>Built for recruiters, interviewers, and teams who want private, verifiable meeting notes on Android.</sub>
