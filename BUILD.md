# BUILD.md — AURA AI build, test & install guide

Everything is designed to work **from a phone only** (no PC): GitHub + GitHub Actions
do the compiling.

## 1. Automatic build (recommended)

Every `push` to any branch runs
[`.github/workflows/android-build.yml`](.github/workflows/android-build.yml):

| Step | What it does |
|---|---|
| JDK 17 (Temurin) | toolchain |
| `./gradlew assembleDebug` | compiles the APK |
| `./gradlew testDebugUnitTest` | runs JVM unit tests (action schema, local planner, plan parser, PDF exporter, cancel bus) |
| artifact upload | **`AURA-AI.apk`** + **`AURA-AI-Source.zip`** |
| `./gradlew lintDebug` | Android Lint, report uploaded as artifact |

Manual run: **Actions → Build AURA AI APK → Run workflow** (`workflow_dispatch`).

### Downloading the APK on your phone

1. GitHub → **Actions** → latest green run.
2. Scroll to **Artifacts** → tap **AURA-AI**.
3. GitHub may ask you to sign in to download artifacts.
4. Unzip if your browser wrapped it → `AURA-AI.apk`.
5. Tap to install → allow unknown sources → open.

> Debug APKs are signed with the standard Android debug keystore — directly installable.

## 2. Local build (if you ever get a computer)

```bash
# requirements: JDK 17, Android SDK (compileSdk 35), internet
./gradlew assembleDebug        # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests
./gradlew lintDebug            # lint report → app/build/reports/
./gradlew assembleRelease      # minified release build (unsigned)
```

Release signing (optional): create `keystore.properties` (never commit it):

```properties
storeFile=/path/to/aura.jks
storePassword=***
keyAlias=aura
keyPassword=***
```

then wire it into `app/build.gradle.kts` `signingConfigs` — or simply use the debug APK.

## 3. First-run setup on Redmi 15 5G (HyperOS)

1. **Install** the APK.
2. Open AURA → complete onboarding (grant mic/camera/contacts/notifications).
3. **Display over other apps** → enable AURA (floating orb + highlight).
4. **Accessibility** → AURA → *AURA Screen Intelligence* → enable (screen read/click/scroll).
   HyperOS: Settings → Additional settings → Accessibility → Downloaded apps.
5. *(Optional)* **AI Providers** screen → paste an API key (OpenAI/Gemini/Groq/OpenRouter)
   → **Test connection**. Without a key, offline commands still work.
6. *(Optional)* Dashboard → **Floating Orb chalu karein**.

## 4. Battery / HyperOS notes

- HyperOS aggressively kills background services: pin AURA in Recents (lock icon) and
  disable battery optimisation for it (Settings → Apps → AURA → Battery → No restrictions).
- OCR/gesture camera run only on demand and release resources immediately.

## 5. Troubleshooting

| Symptom | Fix |
|---|---|
| Actions run fails at Gradle | open the failing step log; dependency/compile errors are fixed by editing code and pushing |
| "Speech recognition unavailable" | install/enable Google app & speech services |
| Highlight does nothing | grant *Display over other apps* |
| Click/type does nothing | enable the Accessibility service |
| Calls/messages stuck at confirmation | the 60s window defaults to Decline — tap Allow in the orb/chat/task monitor |
| Gesture taps not working | Accessibility service required for dispatched gestures |

## 6. Versioning

- `versionCode` / `versionName` live in `app/build.gradle.kts` → bump before releases.
- Room schema is exported to `app/schemas/` (commit it when entities change).
