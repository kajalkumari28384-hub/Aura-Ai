# FEATURE_STATUS.md — honest status log for AURA AI (v2 simplified)

> Last updated: 2026-12-22 · v2 rework
>
> **Legend**
> - ✅ **Implemented** — real code, compiled, unit-tested where applicable
> - 🧪 **Experimental** — implemented but needs on-device validation
> - ⏳ **Pending** — not implemented (reason given)

---

## What v2 is (per user request)

A **voice-first, floating-window-controlled Android agent**: you speak (or type in
the orb), Gemini understands and drives the phone — open any app, search inside it,
or any multi-step task — and keeps listening until you say **Stop / Ruko**.

## Core features

| Feature | Status | Notes |
|---|---|---|
| Gemini-first planning (AI understands anything) | ✅ | Screen observation + last-app + previous instruction passed to the model |
| Google Gemini API key entry in Settings | ✅ | Test connection, save/remove; key encrypted in Android Keystore |
| Offline local planner fallback (no key) | ✅ | volume, app launch, read screen, scroll, settings, youtube/web search… |
| Context follow-ups: "kholo X" → "isme search kar Y" | ✅ | AI path uses observation; offline path handles YouTube + generic search |
| Validated 20-action JSON schema | ✅ | `AgentActionTest` |
| Continuous voice until "Stop" | ✅ | Orb Mic ON = continuous session; auto-restarts on silence/busy/network errors |
| Mic never silently dies | ✅ | Auto-restart (bounded backoff) + partial wake lock while listening |
| Emergency cancel from partial results | ✅ | stop/ruko/bas karo/cancel/band karo/रुको… — `CancelBusTest` |
| Floating orb full control | ✅ | Mic toggle, text command field, pause/resume, stop, hide, confirmation buttons, live status |
| Accessibility actions (launch/click/scroll/type/global/read/highlight) | ✅ | Real `performAction` + `dispatchGesture` with verification |
| TTS replies (hi/en/mixed) | ✅ | Skips mic restart while speaking to avoid self-recognition |
| Auto-save answers (TXT/MD/JSON/HTML/CSV/PDF) | ✅ | MediaStore + verification; `DocumentExporterTest` |
| Live task monitor + safety confirmations (call/message/delete) | ✅ | 60 s timeout defaults to Decline |
| Onboarding + Permissions screens | ✅ | Real permission states |
| Chat screen (text commands, shared text intake) | ✅ | Fallback when you don't want to speak |

## Removed in v2 (user asked to cut "faltu" features)

Camera gesture control · MediaPipe · ML Kit OCR + MediaProjection capture ·
Prompt Studio · Documents library UI · Memory UI · multi-provider screens
(backend kept; Settings exposes Gemini) · Privacy screen · Diagnostics screen.
APK is much smaller without CameraX/ML Kit/MediaPipe.

## Honest limits

- In-app search without AI (offline fallback) clicks a "Search" element by
  description — app-specific layouts vary; with a Gemini key the model reads the
  real screen and picks exact elements.
- Background mic relies on the orb foreground service (microphone type) — HyperOS
  may still require "No restrictions" battery setting + locked app in Recents.
- On-device behaviour (Redmi 15 5G / HyperOS) is 🧪 until tested by the user.

## CI

Green GitHub Actions runs build `AURA-AI.apk` + `AURA-AI-Source.zip` on every push
(compile + unit tests + lint).
