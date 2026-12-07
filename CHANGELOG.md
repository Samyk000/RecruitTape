# Changelog

All notable releases of **RecruitTape** are documented here. Copy any version section directly into a **GitHub Release** alongside your exported `.apk`.

---

## [v3.1] — Refreshed Design, Voice-Reactive Orb, Faster Search & Cleaner Notes

### Highlights
- **Refreshed Studio Look & App Icons**: Updated Light and Dark surfaces with cleaner spacing and readability, six accent colors (*Blood*, *Cobalt*, *Emerald*, *Yellow*, *Violet*, *Off White*), and matching Light/Dark header icons paired with a sleek dark app icon.
- **Voice-Reactive Solve Orb & Header Controls**: Added a smooth constellation orb visualizer on Record, plus minimal top-header pills showing live recording time or background summary progress—tap anytime to jump straight back.
- **Richer Offline Summaries & Cleaner Layout**: Improved on-device AI note detail and real timestamps, kept clickable timestamps neatly at the end of lines, fixed the **No Template** description, and made **Copy** produce clean plain text with no Markdown symbols or timestamps.
- **Faster Search & Smoother Cloud AI**: Instant keyword search across spoken transcripts, stronger retry handling for Cloud providers, and interactive live previews during onboarding.

---

## [v3.0] — Multi-Template Summaries, Full-Transcript Search & Polished Mobile UI

### Highlights
- **Multi-Template Summaries (Keep or Discard)**: Generate and keep side-by-side summaries across different templates for the same meeting—re-running the same template cleanly updates it, while switching templates lets you keep both or replace the previous version.
- **Instant, Glitch-Free Template Switching**: Eliminated lag and selection snap-back on the Summary tab and fixed template drawer freezes, outside-tap unsaved-edit confirmation, and keyboard-first Back navigation.
- **Full-Transcript Search & Smart Storage Cleanup**: Search inside spoken transcripts as well as meeting titles, and automatically clean up redundant temp audio after transcription while preserving **Re-Transcribe** on demand.
- **Model Integrity & Safer Downloads**: Added pre-download free-space checks and pinned SHA-256 verification across all 8 catalog models without requiring login.
- **Refined Onboarding, Cards & Branding**: Added concise highlights to Onboarding Pages 1–2, unified compact height-matched AI model cards, condensed single-line Good Fit badges, streamlined Settings cards, and updated the app icon & launcher badge.

---

## [v2.4] — Polish, Light-First Editorial UX & OpenRouter Model Browser

### Highlights
- **Light Theme by Default**: Fresh installations now launch directly into crisp Archival Daylight mode with zero dark-flash on cold startup, while preserving full Light / Dark / System switching in Settings.
- **Global Dark-Mode Contrast Fix**: Resolved black text visibility issues on translucent cards and Onboarding Slide 3 model names across Light and Dark themes.
- **Upgraded Onboarding Experience**:
  - Redesigned **Slide 1 ("Capture to Clarity")** with minimal harmonic Bezier audio ribbons converging through a glowing prism node into structured speaker-separated notes.
  - Redesigned **Slide 2 ("Every Question. Every Answer.")** with a smooth rotating two-beat Hiring Manager Q&A flow and Bezier signal arc.
  - Balanced full-viewport layouts across tall and compact screens with zero empty bottom voids.
  - Reorganized **Slide 3 ("Set up your AI engines")** with tighter, better-aligned model cards and vertically centered action buttons.
- **Live OpenRouter Model Browser & Cleaner Cloud BYO**:
  - Added **Get Models** for OpenRouter (`GET /api/v1/models`) with an instant search bar—type any model name or type `free` to filter free models, complete with `FREE` and context-size badges.
  - Kept all 4 quick presets (**OpenRouter · OpenAI · Groq · Local**) on a single horizontal line.
  - Upgraded **Voice (STT)** and **LLM** selectors into centered, tactile selectable option cards.
  - Hid Base URL inputs by default (auto-configured by presets) under an optional collapsible **Custom Base URL** toggle.
- **Locked-Step `%`-Only Progress Bar**: Removed the mismatched timer countdown and upgraded to a cleaner, taller (`14dp`) animated progress bar whose fill and `%` readout stay in exact 1:1 sync.
- **Top-Bar Template Editor**: Pinned **Cancel** and **Save** to the top header of the template creation/edit drawer so they stay easily accessible even while typing or dismissing the keyboard.

---

## [v2.3] — Smart Auto Hiring Manager Q&A, Global Processing Indicator & Soft Dark Dock

### Highlights
- **Smart Auto Default Summaries**: Generates clean section-wise summaries without forcing a rigid template, automatically identifying the Hiring Manager and organizing team questions with their answers.
- **Global Processing Status**: Added a minimal floating top pill with live mini progress ring + `%` across all tabs, plus persistent Android status-bar progress notifications with tap-to-open deep linking.
- **Fluid Non-Stalling Progress Engine**: Smooth continuous progress pacing during transcript reading and summary generation.
- **Softened Dark Navigation Rim**: Refined the floating bottom navigation dock border in dark mode to a subtle warm charcoal-grey rim.

---

## [v2.2] — Optimized Meetily-Inspired Summarization & Zero-Flicker Navigation

### Highlights
- Upgraded local & cloud streaming summary pipeline with cleaner prompts, speed calibration, and fast single-pass synthesis.
- Eliminated top-bar flickering during screen transitions and edge-to-edge system bar updates.
