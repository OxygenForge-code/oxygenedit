<p align="center">
  <img src="docs/images/capcraft-512.png" alt="OxygenEdit app icon" width="128">
</p>

<h1 align="center">OxygenEdit</h1>

<p align="center">
  <b>OxygenEdit is an open-source, AI-assisted video editor for Android — no account, no sign-in, and no OxygenEdit server.</b><br>
  It is a fork of <a href="https://github.com/bearcraft-studios/capcraft-android">CapCraft for Android</a>
  (itself a reimplementation of the CapCut editor, built on the
  <a href="https://github.com/jub0t/concat">Concat</a> engine by Jareer Abdullah and contributors),
  extended with an on-phone AI assistant. Many credits to the original maintainers,
  <a href="https://github.com/jub0t">jub0t</a> and the Concat contributors — see [NOTICE](NOTICE).
</p>

<p align="center">
  <a href="https://github.com/OxygenForge-code/oxygenedit/releases"><img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/main/get-it-on-github.png" alt="Get it on GitHub" height="60"></a>
</p>

<p align="center">
  <img alt="Rust engine" src="https://img.shields.io/badge/engine-Rust-lightblue?style=flat&logo=rust&logoColor=white">
  <img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/UI-Kotlin%20%C2%B7%20Jetpack%20Compose-blue?style=flat">
  <img alt="AI assistant: on-device, no sign-in" src="https://img.shields.io/badge/AI%20assistant-on--device%20%C2%B7%20no%20sign--in-00cae0?style=flat">
  <img alt="Minimum: Android 10 (API 29)" src="https://img.shields.io/badge/min-Android%2010%20%28API%2029%29-blue?style=flat">
  <img alt="Target: Android 16 (API 36)" src="https://img.shields.io/badge/target-Android%2016%20%28API%2036%29-blue?style=flat">
  <img alt="License: AGPL-3.0-or-later" src="https://img.shields.io/badge/license-AGPL--3.0--or--later-blue?style=flat">
  <img alt="Status: beta" src="https://img.shields.io/badge/status-beta-lightblue?style=flat">
</p>

<p align="center">
  <a href="#ai-asistan--ai-assistant">AI Assistant</a> ·
  <a href="#editing">Editing</a> ·
  <a href="#filters-effects-and-transitions">Filters, effects &amp; transitions</a> ·
  <a href="#text-and-stickers">Text &amp; stickers</a> ·
  <a href="#captions-and-sound">Captions &amp; sound</a> ·
  <a href="#export-and-home">Export &amp; Home</a> ·
  <a href="#building-instructions">Building</a> ·
  <a href="#releases">Releases</a>
</p>

<br>

<p align="center">
  <img src="docs/images/editor.png" alt="The editor: a moving gradient test clip with a title and a sticker, the transport row, and the timeline with rows for text, stickers, effects and sound" width="250">
  <br>
  <sub>The editor (upstream CapCraft screenshot): preview, transport row, a timeline with rows for text, stickers, effects and sound, and the tools — OxygenEdit adds the AI tool at the front of the dock.</sub>
</p>

<br>

## AI Asistan · AI Assistant

**Giriş yapmadan.** OxygenEdit'te hesap sistemi yoktur; AI asistanı (editörün alt çubuğundaki **AI** aracı) tamamen telefonun kendisinde çalışır.

**No sign-in.** There is no OxygenEdit account and no server of ours. The AI assistant (the **AI** tool at the front of the editor dock) runs on the phone.

### Yazın, planı onaylayın · Type, approve the plan

Komutunuz bir plana çevrilir; hiçbir şey siz **Uygula** demeden değişmez ve her adım kaldırma düğmesiyle (geri al) geri alınabilir bir motor komutudur.

Your command becomes a plan; nothing changes until you tap **Apply**, and every step is an ordinary engine command, so Undo takes it back.

| Söyleyin (TR / EN) | Ne olur · What happens |
|---|---|
| `sessizlikleri kaldır` · *remove the pauses* | Konuşmadaki boşluklar tek adımda kesilir |
| `altyazı ekle` · *add captions* | Otomatik altyazı paneli açılır (model telefonun kendisinde) |
| `9:16 dikey yap` · *make it 9:16* | Tuval dikey formata döner (`16:9`, `1:1` de olur) |
| `hızı 2x yap` · *2x speed* | Seçili klip hızlanır; `yavaşlat` = 0.5x |
| `sesi %50 yap`, `sesi kapat` | Ses düzeyi · volume / mute |
| `yazı ekle: Merhaba` · *add text: …* | Oynatma çubuğuna başlık eklenir |
| `parlaklığı düzelt` · *fix the lighting* | Karenin histogramından otomatik ışık/renk |
| `gürültüyü azalt`, `sesi iyileştir` | Gürültü azaltma / ses netleştirme açılır |
| `ayna çevir`, `döndür`, `dondur`, `böl`, `sil` | Ayna · döndür · kare dondur · böl · sil |
| `başlangıcı 3 saniye kes`, `3-9 arasını kes` | Baştan kırp · aralık kes |
| `geri al` · *undo* | Son adım geri alınır |

### Videoyu görür · It sees the video

**Videoyu gör (çevrimdışı)** düğmesi zaman çizelgesi boyunca kareler örnekler, parlaklık/kontrast istatistiklerini çıkarır ve neyin iyileştirilebileceğini (karanlık görüntü, eksik altyazı, sessizlikler…) önerir. Her öneri yine onayınıza tabidir.

The **Videoyu gör (çevrimdışı)** button samples frames across the timeline, reads their light/colour statistics on the phone, and proposes fixes (dark footage, missing captions, silences…). Every proposal still needs your approval.

### İsteğe bağlı çevrimiçi görme modeli (BYOK) · Optional online vision model

İsterseniz kendi API anahtarınızla bir görme modelini kendiniz bağlayabilirsiniz (**BYOK — Bring Your Own Key**): Paneldeki alanda `https://api.openai.com/v1` gibi OpenAI uyumlu bir uç adresi ve modeli (örn. `gpt-4o-mini`) girersiniz. Anahtar yalnızca bu telefonda, uygulamanın özel alanında saklanır; kareler yalnızca **AI ile gör** düğmesine dokunduğunuzda, seçtiğiniz adrese gider. Modelin önerdiği düzenleme planı da aynı adım listesinden geçer — model videoyu doğrudan değiştiremez, yalnızca plan önerir, siz uygularsınız.

Optionally you can connect your own vision model (BYOK): enter any OpenAI-compatible endpoint and model, with your own key. The key lives only in this app's private storage on this phone; frames are sent only when you tap **AI ile gör**, and only to the endpoint you chose. The model can only *propose* the same plan steps — you approve every edit.

Details, privacy notes and the plan schema: [docs/AI.md](docs/AI.md). Continuing development with an AI coding agent such as [OpenCode](https://opencode.ai) is covered there too (the repo's [AGENTS.md](AGENTS.md) is written for it).

<br>

## Editing

<table align="center">
<tr>
<td align="center"><img src="docs/images/clip-tools.png" alt="A clip selected on the main track with its trim handles and length, and the clip tools: Split, Volume, Animations, Effects, Delete, Speed, Beats and Crop" width="250"></td>
<td align="center"><img src="docs/images/sounds.png" alt="The Sound FX panel: a search field, the kinds Swooshes, Pops, Bells, Booms, Game, Cartoon and Transition, and the sounds Whoosh, Swoosh down, Whip, Riser, Fall and Pop, each with its length and an add button" width="250"></td>
</tr>
<tr>
<td align="center"><sub>A clip selected: split, volume, animations, speed, crop and more</sub></td>
<td align="center"><sub>Sound effects, made by the app</sub></td>
</tr>
</table>

Trim, move, split, delete, duplicate, replace, multi-select, undo/redo, pinch-to-zoom timeline; speed curves, freeze frame, reverse, volume and fades, crop, mask, chroma key, keyframes; overlays and layers with blend modes, opacity, transform and animations.

<br>

## Filters, effects and transitions

<table align="center">
<tr>
<td align="center"><img src="docs/images/filters.png" alt="The Filters panel on the Cinematic shelf: None, Teal and Orange, Moody (chosen) and Cool Blue, each a preview of the clip itself, and an intensity slider with Apply to all" width="250"></td>
<td align="center"><img src="docs/images/effects.png" alt="The Video effects panel: the shelves Motion, Light, Distort, Retro, Stylize, Split and Blur, and the effects Shake, Flash, Pulse, Glitch, VHS, Old Film and Rainbow, each previewed on the frame" width="250"></td>
</tr>
<tr>
<td align="center"><sub>80+ filters, previewed on the clip</sub></td>
<td align="center"><sub>Video effects, on a clip or on a row of their own</sub></td>
</tr>
</table>

<p align="center">
  <img src="docs/images/transitions.png" alt="The Transitions panel at a cut: None, Dissolve, Blur Dissolve, Film Burn, Zoom, Slide, Push, Spin, Swirl, Glitch, RGB Split, Linear Wipe, Iris, Shape Wipe, Light Leak and Cube, every tile animating with the two clips" width="250">
  <br>
  <sub>Transitions, every tile animated with your own clips.</sub>
</p>

Filters, adjustments (HSL, curves, colour wheels), video effects, body effects and transitions.

<br>

## Text and stickers

<table align="center">
<tr>
<td align="center"><img src="docs/images/text.png" alt="The text sheet: the Templates, Fonts, Styles, Effects, Animations and Bubbles tabs, and templates such as BIG NEWS, Weekend, SALE, Day One, WOW!, ROAD TRIP and THE END" width="250"></td>
<td align="center"><img src="docs/images/stickers.png" alt="The Stickers panel on its Labels shelf: NEW, SALE, LIVE, WOW, OMG, LOL, HOT and TOP 10, with the WOW label placed on the preview" width="250"></td>
</tr>
<tr>
<td align="center"><sub>Text: templates, fonts, styles, word art, animations and bubbles</sub></td>
<td align="center"><sub>Stickers, labels and doodles, drawn by the app</sub></td>
</tr>
</table>

Text templates, fonts, styles, word art, bubbles, animations and text-to-speech; stickers, labels, shapes and drawing.

<br>

## Captions and sound

<p align="center">
  <img src="docs/images/captions.png" alt="Captions made on the phone from a speech test clip: a caption on a black plate, a row of caption clips on the timeline, and the tools Enter captions, Auto Captions, Caption templates, Auto lyrics and Import captions" width="250">
  <br>
  <sub>Captions, made on the phone from what is said.</sub>
</p>

Captions made on the phone, typed captions, caption templates and imported subtitles; sound effects, voiceover, extract audio, voice effects, noise reduction and isolate voice.

<br>

## Export and Home

<table align="center">
<tr>
<td align="center"><img src="docs/images/export.png" alt="The export settings: Video, GIF and Photo tabs, and sliders for resolution (480p to 4k, set at 1080p), frame rate (24 to 60, set at 30) and bitrate, with the estimated file size" width="250"></td>
<td align="center"><img src="docs/images/home.png" alt="Home: New video and Edit photo, a row of recent projects, and the tools AutoCut, Retouch, Photo tools, Shoot and record, Auto enhance, Cover maker, Auto captions, Remove background, Adjust speed and Audio tools" width="250"></td>
</tr>
<tr>
<td align="center"><sub>Export at 480p to 4K, 24 to 60 fps, or as a GIF or photo</sub></td>
<td align="center"><sub>Home: start a video or a photo, then your projects</sub></td>
</tr>
</table>

Projects from the phone's videos and photos (or shared to the app), autosave, rename/duplicate/delete; aspect ratios, backgrounds, cover, AutoCut, collage; export at 480p–4K, 24–60 fps, GIF and photo, saved to the gallery and shared. Background removal runs a model downloaded once, on the phone.

| Area | Status |
|---|---|
| Everything above (inherited from CapCraft/Concat) | ✅ |
| AI assistant: typed commands → approved, undoable edit plan (TR/EN, offline) | ✅ |
| AI sees the video: on-phone frame analysis + optional BYOK vision model | ✅ |
| A music library, downloadable effects and templates | ⬜ |
| Accounts, cloud storage, sign-in | 🚫 OxygenEdit is a local app — by design |

<sub>✅ works today · ⬜ not started · 🚫 not planned</sub>

<br>

## Building Instructions
*One Gradle command builds the app: it compiles the Rust engine with [cargo-ndk](https://github.com/bbqsrc/cargo-ndk) and generates the Kotlin bindings. FFmpeg and sherpa-onnx are fetched and built first, once.*

* Clone this repository
* Make sure you have at least 10 GB of free disk space
* In `src`, with `ANDROID_HOME` pointing at your Android SDK:
  ```
  scripts/ffmpeg-mobile.sh aarch64-linux-android
  scripts/sherpa-mobile.sh aarch64-linux-android
  eval "$(scripts/mobile-env.sh aarch64-linux-android)"
  ```
* then enter `src/crates/oxygenedit-android/android` and run `./gradlew assembleRelease`.
* The AI parser's unit tests (no device needed once the env above is prepared):
  `./gradlew :app:testDebugUnitTest`

Build time dependencies:

<details>
  <summary>required tools</summary>

  ```
      Linux or macOS (on Windows, WSL)
      rustup (it installs the Rust release rust-toolchain.toml names)
      rustup target add aarch64-linux-android
      cargo install cargo-ndk --version 4.1.2 --locked
      Android SDK (API 37) and NDK 29.0.14206865
      JDK 17 or newer
      cmake, make, clang (libclang-dev), curl
  ```
</details>

*Builds are only tested in WSL Ubuntu on Windows 11.*

<br>

## Releases

Releases are built by the workflow in [docs/release-workflow.yml](docs/release-workflow.yml): copy that file to `.github/workflows/release.yml` in the repository (GitHub only runs workflows from that path; it is delivered under `docs/` because the token used to push this change was not allowed to write `.github/workflows/` directly). Pushing a version tag then builds the APK (64-bit ARM) signed with the release key and leaves a **draft** GitHub release named after the tag — fill in “What's Changed” and publish it.

1. Set `oxygenedit.version` and `oxygenedit.versionCode` in `src/crates/oxygenedit-android/android/gradle.properties` (the build checks the two agree; `0.1.0-beta` → `10001`).
2. Add the repository secrets `OXYGENEDIT_KEYSTORE_BASE64`, `OXYGENEDIT_KEYSTORE_PASSWORD`, `OXYGENEDIT_KEY_ALIAS`, `OXYGENEDIT_KEY_PASSWORD` (base64 of the keystore). The workflow also accepts the upstream `CAPCRAFT_*` secret names.
3. Tag and push: `git tag v0.1.0-beta && git push origin v0.1.0-beta`.

A manual run (Actions › Release › Run workflow) is a dry run: it builds the APK at the version in `gradle.properties` and keeps it as the run's artifact, and releases nothing. Without a release key a manual run is signed with the debug key; a tagged release never is.

<br>

## License

[AGPL-3.0-or-later](LICENSE). OxygenEdit is a modified build of CapCraft for Android / Concat (see [NOTICE](NOTICE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)); it is not affiliated with, endorsed by or connected to ByteDance or CapCut. Internal engine identifiers inherited from upstream (the `capcraft.*` effect package ids and the `capcraft…` timeline-extra keys stored inside project files) are kept unchanged so existing projects and effects keep working.

<br>

## Misc info for myself

Try to use [semantic commit](https://kapeli.com/cheat_sheets/Semantic_Commits.docset/Contents/Resources/Documents/index) messages. Use `feat:` / `fix:` / `chore:` prefixes, as upstream does.
