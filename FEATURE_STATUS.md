# FEATURE_STATUS.md — honest status log for AURA AI

> Last updated: 2026-12-21 · Session 1
>
> **CI status:** ✅ GitHub Actions `Build AURA AI APK` run `50830876480` — **SUCCESS**
> (assembleDebug + all unit tests + lintDebug green; artifacts `AURA-AI.apk` ≈64 MB and
> `AURA-AI-Source.zip` uploaded). On-device behaviour is still marked 🧪 below until
> tested on the Redmi 15 5G.
>
> **Legend**
> - ✅ **Implemented** — real code paths, compiled, unit-tested where applicable
> - 🧪 **Experimental** — implemented and compiles, but needs on-device validation
> - ⚠️ **Restricted** — implemented within Android/platform limits (documented)
> - ⏳ **Pending** — not yet implemented (reason given)

---

## 1. Agent core

| Feature | Status | Notes |
|---|---|---|
| Observe→Plan→Act→Verify engine (`AgentEngine`) | ✅ | Real loop with retries, per-step verification, honest failure reporting |
| Validated action schema (20 types, `AgentAction`) | ✅ | Unknown/invalid actions rejected before execution · `AgentActionTest` |
| Offline local planner (en/hi/roman/Hinglish) | ✅ | `LocalPlannerTest` covers 12 instruction families |
| JSON plan parser (fences, prose, nested braces) | ✅ | `PlanParserTest` (9 cases) |
| Live task monitor (status per step, attempts, verify) | ✅ | StateFlow-driven, no simulated progress |
| Sensitive-action confirmation (call/message/delete) | ✅ | 60 s timeout defaults to Decline |
| Emergency cancel via `CancelBus` | ✅ | `CancelBusTest`; partial-voice path is local + synchronous |
| Pause / Resume (orb, notification, screen) | ✅ | Cooperative, checked between and inside steps |
| Screen observation in planner prompt | ✅ | Bounded: ≤400 nodes / 4000 chars text / 80 prompt elements |

## 2. AI providers

| Feature | Status | Notes |
|---|---|---|
| OpenAI (Chat Completions, SSE streaming) | ✅ | `OpenAiCompatibleClient` |
| Groq / OpenRouter / custom OpenAI-compatible | ✅ | Same client, different base URL |
| Gemini (`streamGenerateContent?alt=sse`) | ✅ | `GeminiClient` |
| Model + provider selection UI | ✅ | Persisted in DataStore |
| Connection test (real round-trip) | ✅ | Providers + Diagnostics screens |
| Streaming with in-chat stop | ✅ | OkHttp call cancelled on coroutine cancel |
| API keys never hardcoded | ✅ | AES-GCM via Android Keystore (`KeystoreCrypto`) |
| Offline mode without keys | ✅ | Local commands + honest help message |

## 3. Screen intelligence

| Feature | Status | Notes |
|---|---|---|
| AccessibilityService capture (nodes + text) | ✅ | `NodeScanner` with hard bounds |
| Click (node / ancestor / gesture fallback) | ✅ | Real `performAction` + `dispatchGesture` |
| Scroll (scrollable node or real swipe) | ✅ | Verified by content-hash change |
| Type text (`ACTION_SET_TEXT`) | ✅ | Verified by reading field back |
| Global back/home/recents | ✅ | |
| Guide / Highlight overlay (pulse animation) | ✅ | `FLAG_NOT_TOUCHABLE` — never blocks touch |
| Highlight all visible options | ✅ | Clickable/scrollable nodes |
| Highlight OCR matches | ✅ | ML Kit text → selector match |
| MediaProjection one-shot capture + ML Kit OCR | 🧪 | Compiles; needs on-device permission-flow validation. Latin + Devanagari models bundled in APK |
| Semantic element matching (LLM uses exact node text) | ✅ | Observation JSON includes real texts/ids |
| Assistive tap dispatch from gesture cursor | ✅ | Requires accessibility service (by Android design) |

## 4. Voice

| Feature | Status | Notes |
|---|---|---|
| SpeechRecognizer input (hi-IN / en-IN / auto) | ✅ | Partial + final results |
| Emergency words from **partial** results | ✅ | stop/ruko/bas karo/cancel/band karo/रुको/बस/बंद करो… |
| TextToSpeech replies (auto hi for Devanagari) | ✅ | Skips speaking after user cancel |
| Continuous listening mode | ✅ | Bounded auto-restart on busy/timeout errors |
| Voice → agent instruction | ✅ | `ServiceLocator` wiring |

## 5. Control surfaces

| Feature | Status | Notes |
|---|---|---|
| Floating orb: drag / expand / collapse / hide / OFF | ✅ | Compose overlay + lifecycle owners |
| Orb: mic, text command, pause/resume/stop | ✅ | Touch outside orb always passes through |
| Orb notification: STOP / PAUSE / RESUME / SHOW | ✅ | `AgentActionReceiver` |
| Dashboard quick commands | ✅ | Routed through the real agent |
| Share-to-AURA (ACTION_SEND text → chat) | ✅ | |

## 6. Gestures

| Feature | Status | Notes |
|---|---|---|
| CameraX front-camera frame pipeline | ✅ | 320×240 analysis, Y-plane direct |
| Built-in motion engine (centroid cursor, dwell-tap, swipe, pinch-split) | 🧪 | Real frame diffing — needs on-device tuning; calibration supported |
| MediaPipe hand tracking path | 🧪 | Real `GestureRecognizer` code; active only if `gesture_recognizer.task` was downloaded during build (best-effort Gradle task, build never fails without it) |
| Sensitivity / dwell sliders + persistence | ✅ | |
| Normal touch never disabled | ✅ | Cursor layer is draw-only |

## 7. Saving & library

| Feature | Status | Notes |
|---|---|---|
| Auto-save completed AI answers | ✅ | Verified via MediaStore re-query |
| Formats TXT / MD / JSON / HTML / CSV | ✅ | `DocumentExporterTest` |
| PDF export (hand-built PDF 1.4) | ✅ | Byte-accurate xref verified in unit test; non-Latin glyphs → `?` (base-14 fonts) ⚠️ limitation |
| DownloadManager downloads + status polling | ✅ | 30 s window, real status/reason |
| Documents library: search / open / share / delete | ✅ | Delete verified against MediaStore |
| Folder: `Downloads/AuraAI` | ✅ | |

## 8. Memory, prompts, privacy

| Feature | Status | Notes |
|---|---|---|
| Room memory CRUD + search + JSON export + wipe | ✅ | |
| Memory injected into chat context (opt-in) | ✅ | |
| Prompt Studio enhance (local template engine) | ✅ | Works without key |
| Prompt Studio AI enhance + translate | ✅ | Needs provider |
| Templates / history / favourites / copy / share | ✅ | |
| Privacy screen with real data controls | ✅ | Each switch hits real storage |

## 9. Performance

| Feature | Status | Notes |
|---|---|---|
| Bounded scanner & prompt sizes | ✅ | Protects 6 GB RAM devices |
| On-demand OCR / camera (start on tap, release on dispose) | ✅ | |
| Lifecycle-aware services, START_NOT_STICKY | ✅ | |
| In-memory log ring buffer (600 entries) | ✅ | |
| Battery-saver setting | ⚠️ | Setting exists and is persisted; aggressive extra throttling policies pending |

## 10. CI / DevOps

| Feature | Status | Notes |
|---|---|---|
| Build + unit tests on push / PR / manual | ✅ | `android-build.yml` |
| `AURA-AI.apk` artifact | ✅ | debug-signed, installable |
| `AURA-AI-Source.zip` artifact | ✅ | `git archive` of HEAD |
| Lint step + report artifact | ✅ | |
| Release signing automation | ⏳ | Needs user-provided keystore secrets |

---

## Pending tasks (next session)

1. **On-device QA pass** on Redmi 15 5G / HyperOS: accessibility flows, orb IME focus,
   MediaProjection OCR flow, gesture tuning (all 🧪 items above).
2. **Battery-saver deep integration**: pause camera analysis when battery < 15 %,
   defer OCR, reduce orb notification updates.
3. **Release signing workflow** (GitHub secrets → signed `AURA-AI-release.apk`).
4. **Optional**: true contact-name → WhatsApp chat deep link fallback UI when wa.me
   cannot resolve; in-app image viewer for downloaded pictures.
5. **Optional**: bundle MediaPipe model as a repo LFS asset to guarantee availability.

## Known limitations (by design / platform)

- PDF export renders only Latin-1 glyphs (base-14 fonts); use MD/TXT/HTML for Hindi content.
- Background activity starts can be blocked by Android when only the orb service is alive —
  AURA reports this honestly and asks the user to foreground the app.
- `QUERY_ALL_PACKAGES` is intentionally **not** used (Play policy); app discovery uses the
  standard launcher-intent query.
- MediaProjection OCR never persists screenshots — one frame, in-memory, then released.
