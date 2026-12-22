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
| Gemini-first AI planning (screen context + follow-ups like "isme search kar X") | ✅ implemented |
| Offline local planner fallback (no API key needed) | ✅ implemented + unit tested |
| Validated JSON action schema (20 action types) | ✅ implemented + unit tested |
| Floating orb: mic (continuous), text command, pause/stop/hide | ✅ implemented |
| Continuous voice until you say Stop/Ruko — mic auto-restarts, wake-lock kept | ✅ implemented |
| Emergency cancel from partial voice (stop/ruko/bas karo/cancel/band karo) | ✅ implemented |
| AccessibilityService: launch apps, click, scroll, type, read screen, highlight | ✅ implemented |
| Hindi/English/Hinglish voice + TTS replies | ✅ implemented |
| Auto-save AI answers (TXT/MD/JSON/HTML/CSV/PDF) | ✅ implemented |
| Live task monitor (real steps, retries, safety confirmations) | ✅ implemented |
| API keys in Android Keystore (never hardcoded) | ✅ implemented |
| GitHub Actions: APK + source ZIP on every push | ✅ `AURA-AI.apk`, `AURA-AI-Source.zip` |

**Removed in v2 (simplified):** camera gestures, OCR screen capture, Prompt Studio,
Documents/Memory UI, multi-provider screens, Privacy/Diagnostics screens.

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
