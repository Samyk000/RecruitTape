<div align="center">

<br />

<!-- Hero Banner -->
<img src="docs/images/hero-banner.png" alt="RecallTape — Record. Transcribe. Summarize." width="100%" />

<br /><br />

# **RecruitTape**

### *Capture any conversation. Walk away with crystal-clear notes, every question, and every answer.*

<p>
  <strong>Private, local-first Android meeting recorder & AI brief studio — zero meeting bots, zero cloud lock-in.</strong>
</p>

<p>
  <a href="#-releases--downloads"><img src="https://img.shields.io/badge/Release-v3.0-D92D20?style=for-the-badge&logo=android&logoColor=white" alt="Release v3.0" /></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B_(API_24)-1F2937?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Privacy-100%25_Local--First-047857?style=for-the-badge" alt="100% Local-First" />
  <img src="https://img.shields.io/badge/Open_Source-Contributions_Welcome-4F46E5?style=for-the-badge" alt="Open Source" />
</p>

<p>
  <a href="#-see-it-in-action">Preview</a> ·
  <a href="#-what-makes-recruittape-different">Features</a> ·
  <a href="#-how-it-works">How It Works</a> ·
  <a href="#-local-ai-or-your-own-cloud">AI Engines</a> ·
  <a href="#-releases--downloads">Releases</a> ·
  <a href="#-for-developers--contributors">For Developers</a>
</p>

</div>

---

## ✨ Why RecruitTape?

> **Meetings shouldn't require awkward AI bots joining your call — or handing sensitive hiring conversations to a third-party cloud.**

RecruitTape sits quietly on your phone. Tap record on any intake sync, interview debrief, client call, or brainstorm — even with your screen turned off. Your audio is transcribed with automatic speaker separation and transformed into structured, verifiable notes where **every key point links straight back to the exact second it was spoken**.

- 🚫 **Zero Meeting Bots** — Records cleanly on your Android phone with no bots crashing your Zoom, Meet, or Teams call.
- 🔒 **Private by Design** — Audio, transcripts, and notes stay on your phone by default.
- 🎯 **Built for Clarity** — Automatically recognizes who is answering questions (like a **Hiring Manager**) and organizes every **Question → Answer** exchange effortlessly.
- ⚡ **Your AI, Your Way** — Run 100% offline on-device, connect OpenRouter (including free models), OpenAI, Groq, or Local Ollama — or mix and match Voice & LLM freely.

---

## 📱 See It in Action

<div align="center">
  <img src="docs/images/app-preview.png" alt="RecruitTape App Preview — Studio Recorder, Live Transcript & Waveform, and Structured Meeting Summary" width="100%" />
  <br />
  <sub><em>Left: Studio Recorder · Center: Live Transcript &amp; Audio Waveform · Right: Structured Meeting Summary</em></sub>
</div>

---

## 🧩 What Makes RecruitTape Different

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🎙️ One-Tap Studio Capture</h3>
      <p>Start recording instantly with a live acoustic waveform, rolling timer, and reliable background foreground capture—even when your phone screen is locked.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🗣️ Automatic Speaker Split</h3>
      <p>Automatically separates voices in multi-person calls and gives you tap-to-rename color-coded speaker pills across the entire transcript.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🧠 Smart Auto & Hiring Manager Q&A</h3>
      <p>Works out of the box with <strong>Smart Auto</strong>—no template required. Identifies the Hiring Manager automatically and pairs every team question with their answer.</p>
    </td>
    <td width="50%" valign="top">
      <h3>📝 Custom Summary Templates</h3>
      <p>Prefer a specific layout? Switch between built-in briefs or build your own topic-neutral custom templates with quick starter layouts.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>⏱️ Tap-to-Verify Timestamps</h3>
      <p>Every summary highlight and transcript line stays anchored to audio timecodes. Tap any timestamp to jump straight to that exact moment in the recording.</p>
    </td>
    <td width="50%" valign="top">
      <h3>📋 JD Studio & Version Diff</h3>
      <p>Turn hiring intake notes directly into polished Job Descriptions and track revisions side-by-side with visual added/removed diffing.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🌐 Live OpenRouter Model Picker</h3>
      <p>Using Cloud BYO? Tap <strong>Get Models</strong> with OpenRouter selected to browse live models, search by name, or type <code>free</code> to filter free models in one tap.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🎨 Thoughtful Mobile Craft</h3>
      <p>Light & Dark editorial themes, 4 custom accent palettes, floating top processing pill, Android status-bar progress, and fluid haptics.</p>
    </td>
  </tr>
</table>

---

## 🔄 How It Works

<div align="center">
  <img src="docs/images/workflow-diagram.png" alt="RecruitTape Workflow — Record, Transcribe, Summarize, and Take Action" width="100%" />
</div>

<br />

| Step | Stage | What Happens |
| :---: | :--- | :--- |
| **01** | **Capture Audio** | Tap record on any room call or meeting. Audio is safely archived on-device (`M4A` compact or lossless `WAV`). |
| **02** | **Transcribe & Split Speakers** | Local Parakeet/Whisper (or Cloud Whisper) converts speech into timestamped lines and splits speakers automatically. |
| **03** | **Generate Smart Notes** | **Smart Auto** reads the transcript and structures key takeaways, speaker contributions, and **Questions & Hiring Manager Answers**—or uses any custom template you pick. |
| **04** | **Verify, Export & Reuse** | Tap any timestamp to replay audio, copy clean Markdown, or draft and diff a Job Description inside **JD Studio**. |

---

## ⚡ Local AI or Your Own Cloud

You are never locked into one provider. Mix a **Local Voice model** with a **Cloud LLM**, or run **100% offline** on your phone:

<table>
  <thead>
    <tr>
      <th align="left">Mode</th>
      <th align="left">Best For</th>
      <th align="left">Supported Engines</th>
      <th align="left">Privacy & Cost</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td><strong>📱 100% Local On-Device</strong></td>
      <td>Maximum privacy, flights, offline interviews, zero API costs</td>
      <td><strong>Voice:</strong> Parakeet TDT 0.6B, Whisper Base / Small / Medium<br/><strong>LLM:</strong> Gemma 2 2B, Llama 3.2 3B, Qwen 2.5 3B, Qwen 3.5 4B</td>
      <td>Never leaves your device · Free forever</td>
    </tr>
    <tr>
      <td><strong>☁️ Cloud BYO (Bring Your Own Key)</strong></td>
      <td>Instant ultra-fast summaries on any phone, huge context windows</td>
      <td>One-tap presets for <strong>OpenRouter</strong> (with live <em>Get Models</em> & <code>free</code> filter), <strong>OpenAI</strong>, <strong>Groq</strong>, or <strong>Local Ollama</strong></td>
      <td>Direct to your chosen provider · API key encrypted via Android Keystore</td>
    </tr>
  </tbody>
</table>

---

## 📦 Releases & Downloads

> **Latest Version: `v3.0`** · See full release notes in **[CHANGELOG.md](CHANGELOG.md)**.

### Installing on Android
1. Open the **[Releases](../../releases)** page of this repository and download the latest `RecruitTape-v3.0.apk`.
2. Tap the downloaded `.apk` on your Android device (allow *"Install unknown apps"* if prompted).
3. Complete the 3-step onboarding to download one local Voice + LLM model **or** connect your own Cloud BYO provider (including free OpenRouter models).

### Highlights in `v3.0`
- 📝 **Multi-Template Summaries (Keep or Discard)** — Keep multiple template summaries side-by-side per meeting or replace old ones cleanly, with instant, lag-free template switching.
- 🔍 **Full-Transcript Search & Storage Optimization** — Search matches spoken words inside transcripts too, and temporary 16 kHz audio cleans up automatically after transcription without breaking **Re-Transcribe**.
- 🛡️ **Verified Model Downloads & Privacy Hardening** — Pinned SHA-256 verification across all 8 catalog models, free-storage checks before downloads, and local-only backup exclusions (`allowBackup="false"`).
- 📱 **Compact Cards & Balanced Onboarding** — Unified height-matched model cards across Onboarding and **Settings → Local**, cleaner 1-line model fit badges, 3-tile Phone Hardware card, and updated app icon.

---

<br />

## 🛠️ For Developers & Contributors

<details open>
<summary><strong>Architecture & Tech Stack</strong></summary>

<br />

RecruitTape is built with **100% Kotlin** and **Jetpack Compose (Material 3)** following an **MVVM + Local-First Repository** architecture with zero external backend dependencies.

```text
┌────────────────────────────────────────────────────────────────────────────┐
│                            Jetpack Compose UI (M3)                         │
│   Onboarding · Studio Recorder · Meetings & Detail · JD Studio · Settings  │
└────────────────────────────────────┬───────────────────────────────────────┘
                                     │ StateFlow / Unidirectional UI Events
┌────────────────────────────────────▼───────────────────────────────────────┐
│                         ViewModels & AppContainer                          │
│        RecordViewModel · MeetingsViewModel · ModelsViewModel · JdVM        │
└──────────────┬──────────────────────────────────────────┬──────────────────┘
               │                                          │
┌──────────────▼────────────────────┐      ┌──────────────▼──────────────────┐
│        Local Persistence          │      │      Hybrid Inference Layer     │
│  • Room SQLite (Meetings, Notes,  │      │  • Sherpa-ONNX (Parakeet INT8)  │
│    Transcripts, Templates, JDs)   │      │  • Llamatik JNI (Whisper/GGUF)  │
│  • DataStore Preferences          │      │  • OkHttp SSE Streaming BYO API │
│  • Android Keystore AES-256-GCM   │      │  • Resumable Model Downloader   │
└───────────────────────────────────┘      └─────────────────────────────────┘
```

| Layer | Technologies |
| :--- | :--- |
| **UI & Motion** | Jetpack Compose, Material 3, Custom Canvas & Spring Physics, Edge-to-Edge Insets, Adaptive Refresh Rate |
| **Audio Pipeline** | `AudioRecord` PCM capture, Foreground `RecordingService`, M4A AAC / WAV archival, Live VAD & Speaker Diarization |
| **On-Device AI** | Sherpa-ONNX (`Parakeet TDT 0.6B INT8`), Llamatik (`llama.cpp` / `whisper.cpp` native ARM64 GGUF/GGML) |
| **Cloud BYO AI** | OkHttp 4 SSE streaming (`OpenRouter`, `OpenAI`, `Groq`, `Ollama`), OpenRouter `/api/v1/models` live catalog |
| **Data & Security** | Room (`2.7.0`) + KSP, Jetpack DataStore, Android Keystore (`AES/GCM/NoPadding`) for BYO API keys |

</details>

<details>
<summary><strong>Building from Source</strong></summary>

<br />

### Prerequisites
- **Android Studio** Ladybug / Meerkat or newer
- **JDK 11+** & **Android SDK 36** (`minSdk = 24`, `targetSdk = 36`)
- Native ABIs configured: `arm64-v8a`, `x86_64`

### Clone & Build
```bash
git clone https://github.com/<your-username>/recruittape.git
cd recruittape

# Build debug APK
gradle :app:assembleDebug

# Run local JVM / Robolectric tests
gradle :app:testDebugUnitTest
```

### Publishing a GitHub Release
1. Generate a signed release `.apk` or `.aab` via **Android Studio** (`Build → Generate Signed Bundle / APK`) or your build environment's **Export APK/AAB** menu.
2. Create a new tag & release on GitHub (e.g., `v3.0`).
3. Copy the matching section from **[CHANGELOG.md](CHANGELOG.md)** into the release description and attach the `.apk` file under **Assets**.

</details>

<details>
<summary><strong>Security & Privacy Guarantees</strong></summary>

<br />

- **Local-First Storage**: Recordings, transcripts, templates, summaries, and Job Descriptions live strictly inside your app's private Android storage and Room database.
- **Hardware-Backed Encryption**: Optional Cloud BYO API keys are encrypted using `AES/GCM/NoPadding` with keys generated and held inside `AndroidKeyStore`.
- **HTTPS Enforcement**: Remote BYO endpoints enforce HTTPS; plain HTTP is permitted strictly for local loopback hosts (`127.0.0.1`, `localhost`, `10.0.2.2`) such as Local Ollama.
- **Minimal Permissions**: Only requests `RECORD_AUDIO`, foreground microphone service, and optional `POST_NOTIFICATIONS` for background recording/processing status.

</details>

---

## 🤝 Contributing

Contributions, bug reports, new summary template ideas, and UX refinements are warmly welcome!

1. Fork the repository
2. Create your feature branch (`git checkout -b feat/my-improvement`)
3. Commit your changes cleanly (`git commit -m "Add my improvement"`)
4. Push to your branch and open a Pull Request

---

<div align="center">

<sub>Built with care for recruiters, interviewers, and anyone who values private, effortless meeting clarity.</sub>

</div>
