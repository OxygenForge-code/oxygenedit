# AGENTS.md — working on OxygenEdit (for OpenCode and other AI coding agents)

OxygenEdit is a fork of CapCraft for Android: a Rust video-editing engine (Concat) with a
Kotlin/Jetpack Compose Android app, plus an on-phone AI assistant. Read this file first; it is
written so an agent (e.g. OpenCode) can continue the work without re-deriving it.

## Layout

- `src/Cargo.toml` — Rust workspace. Engine crates: `src/crates/concat-*` (upstream, do not rename).
- `src/crates/oxygenedit-android/` — the phone library crate (`oxygenedit-android`, lib
  `oxygenedit_android`) and the Android app under `android/`.
  - Kotlin package: `com.oxygenforge.oxygenedit` (UniFFI bindings are generated into
    `com.oxygenforge.oxygenedit.core` — see `uniffi.toml`; they are a build artifact, never edit/commit them).
  - UI: `android/app/src/main/java/com/oxygenforge/oxygenedit/ui/editor/` (`EditorViewModel.kt`
    holds the `Panel` sealed class, `Dock.kt` the bottom tool bar, `panels/PanelHost.kt` maps
    every `Panel` to its sheet).
- `.github/workflows/release.yml` — tag-triggered APK release (draft release). See README §Releases.

## The AI assistant (the OxygenEdit addition)

- `ui/editor/panels/AiParser.kt` — **pure Kotlin, no Android types.** Turns a Turkish/English
  command into `List<AiStep>` (`AiKind` + payload). Unit-tested in
  `android/app/src/test/.../AiParserTest.kt` — keep new intents covered there.
- `ui/editor/panels/AiAssistant.kt` — the panel UI, plan execution, on-phone frame analysis
  (`sampleFrames` over the main track via the engine's `still()`), and the optional BYOK
  (bring-your-own-key) OpenAI-compatible vision call. **No account, no OxygenEdit server:**
  settings live in the app-private `oxygenedit-ai` SharedPreferences; frames leave the phone
  only when the user taps the online button, and only to the endpoint they configured.
- Hard rule: a model (or the parser) may only *propose* `AiStep`s. Execution goes through the
  existing `EditorViewModel` methods (`edit {}`, `patch`, `command`, `toggleCleaner`, …), so
  every AI edit is a normal undoable engine command. Never invent a new engine command from
  model output; whitelist `AiKind`s and drop anything else.

## Invariants — do not "clean these up"

- Effect package ids `capcraft.*` / `concat.*` and timeline-extra keys (`capcraftCaptions`,
  `capcraftBeats`, `capcraftLinkage`, `capcraftQuality`, …) are **stored inside project files**
  and the effect catalogue. Renaming them breaks existing projects and effects.
- Time crosses the Rust↔Kotlin bridge in whole microseconds (`...Us` names).
- Engine calls never run on the main thread: use `Threads.commands` / `Threads.thumbnails`
  (see `engine/Engine.kt`) and `vm.edit { }` for edits.
- Keep the upstream attribution intact: root `NOTICE`, `THIRD_PARTY_NOTICES.md`, `LICENSE` (AGPL-3.0-or-later).

## Build & test

Requires ~10 GB free disk, Android SDK (API 37), NDK 29.0.14206865, JDK 17+, Rust (see
`src/rust-toolchain.toml`), `cargo-ndk 4.1.2`, cmake/clang. Full steps in README §Building:

```bash
cd src
scripts/ffmpeg-mobile.sh aarch64-linux-android
scripts/sherpa-mobile.sh aarch64-linux-android
eval "$(scripts/mobile-env.sh aarch64-linux-android)"
cd crates/oxygenedit-android/android
./gradlew :app:testDebugUnitTest   # AI parser tests (fast)
./gradlew assembleRelease          # full APK (slow: builds FFmpeg + Rust)
```

Rust host tests: `cd src && cargo test -p oxygenedit-android` (needs the same native deps the
phone build fetches; expect a long first build).

## Versioning & releases

`oxygenedit.version` / `oxygenedit.versionCode` in
`src/crates/oxygenedit-android/android/gradle.properties` must agree (the Gradle build checks;
`0.1.0-beta` → `10001`). Tags look like `v0.1.0-beta`. Release signing secrets are
`OXYGENEDIT_KEYSTORE_*` / `OXYGENEDIT_KEY_*` (the workflow and Gradle build also accept the
upstream `CAPCRAFT_*` names as fallback).

## Style

Semantic commit messages (`feat:`, `fix:`, `chore:`), as upstream. Match the surrounding code's
comment voice — the codebase is heavily documented; keep that density when you add features.
