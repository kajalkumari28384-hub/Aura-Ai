# AURA AI — Universal Android Mobile Agent

<p align="center">
  <b>Observe → Plan → Act → Verify</b><br/>
  Hindi · English · Hinglish voice + screen intelligence · Floating AI orb · Multi-provider AI
</p>

---

## What is this?

AURA AI is a **native Android AI mobile agent** built with Kotlin, Jetpack Compose and
Material 3. It understands natural instructions, plans structured actions with a
configured AI provider (or a built-in offline planner), observes the authorised screen
through an `AccessibilityService`, executes validated actions, verifies results and
recovers from errors — with **immediate voice cancellation** and a **floating control orb**.

> **Target device:** Redmi 15 5G (6 GB RAM) · Xiaomi HyperOS · minSdk 26 · targetSdk 34

## Features (implemented)

| Area | Status |
|---|---|
| Observe→Plan→Act→Verify agent engine | ✅ implemented |
| Validated JSON action schema (20 action types) | ✅ implemented + unit tested |
| Offline local planner (no API key needed) | ✅ implemented + unit tested |
| AI providers: OpenAI · Gemini · Groq · OpenRouter · Custom | ✅ real SSE streaming, test connection |
| Android Keystore encrypted API keys | ✅ implemented |
| AccessibilityService screen intelligence | ✅ capture / click / scroll / type / global actions |
| Guide / Highlight / Assisted highlight overlay | ✅ draw-only overlay (never blocks touch) |
| MediaProjection + ML Kit OCR (Latin + Devanagari) | ✅ one-shot capture, on-device |
| Voice: SpeechRecognizer + TTS (hi/en/mixed) | ✅ implemented |
| Emergency cancel (stop/ruko/bas karo/cancel/band karo) | ✅ partial-result, no cloud wait |
| Floating draggable orb (mic/text/pause/stop/hide/off) | ✅ foreground service + NOT_TOUCH_MODAL |
| Gesture control: CameraX + motion engine + MediaPipe | ✅ motion engine always; MediaPipe when model bundled |
| Auto-save AI answers (TXT/MD/JSON/HTML/CSV/PDF) | ✅ MediaStore + verification |
| Personal memory (Room) + export/wipe | ✅ implemented |
| Prompt Studio (enhance/translate/templates/favorites) | ✅ local engine + AI path |
| Live task monitor (real steps, retries, verification) | ✅ no fake progress |
| Safety confirmations for call/message/delete | ✅ 60s timeout → decline |
| Diagnostics with live logs | ✅ implemented |
| GitHub Actions: APK + source ZIP on every push | ✅ `AURA-AI.apk`, `AURA-AI-Source.zip` |

See **[FEATURE_STATUS.md](FEATURE_STATUS.md)** for the honest per-feature breakdown
(implemented / experimental / restricted / pending).

## Quick start (phone-only workflow)

1. Open this repository on your phone (GitHub app / browser).
2. Tap **Actions → Build AURA AI APK → Run workflow** (any push also triggers it).
3. When the run is green, open the run → **Artifacts → AURA-AI** → download.
4. Install the APK (allow "install from unknown sources" for your browser/file manager).
5. Open AURA → onboarding → grant permissions → enable **AURA Screen Intelligence**
   in Android Accessibility settings → start chatting/voicing commands.

Full build/reference docs: **[BUILD.md](BUILD.md)**.

## Architecture (short)

```
Voice / Chat / Orb / Dashboard
          │
          ▼
   ┌─────────────┐   plan (JSON)   ┌──────────────────┐
   │ AgentEngine  │ ──────────────► │ LocalPlanner      │  (offline, no key)
   │ Observe →    │ or              │ AiRepository      │  (OpenAI/Gemini/Groq/OpenRouter)
   │ Plan → Act → │ ◄────────────── │ PlanParser+schema │
   │ Verify       │                 └──────────────────┘
   └──────┬──────┘
          │ validated AgentAction (sealed, whitelisted)
          ▼
   ActionExecutor ──► AccessibilityService / DownloadManager / MediaStore /
                      AudioManager / Settings / Contacts (confirmed) / SAF
          │
          ▼
   TaskMonitor (StateFlow) + verification detail + AppLogger
```

Cancellation flows through a process-wide `CancelBus` (voice partials, orb, notification)
and invalidates pending jobs immediately — never waiting on the cloud.

## Safety rules baked in

- Sensitive actions (**call / message / delete**) always require explicit confirmation,
  with a 60-second timeout that defaults to **Decline**.
- API keys are stored only as AES-GCM ciphertext in the Android Keystore.
- The highlight overlay is `FLAG_NOT_TOUCHABLE`; the orb passes all outside touches through.
- No passwords, OTPs or hidden recording — ever.
- External screen content is treated as untrusted observation data.

## Repository layout

```
.github/workflows/android-build.yml   CI: build + test + lint + artifacts
app/src/main/java/com/aura/ai/       Kotlin sources (agent, ai, ui, …)
app/src/test/java/com/aura/ai/       JVM unit tests (schema, planner, parser, PDF, cancel)
app/src/main/res/                    Compose-free resources (manifest, icons, xml configs)
BUILD.md                             Build & install guide
FEATURE_STATUS.md                    Honest feature status log
```

## License

Use and modify freely for personal/educational purposes; comply with Google Play policy
and local law when distributing.
