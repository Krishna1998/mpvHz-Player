# HorizonPlayer Media Extractor Plugin (Companion APK)

Standalone optional companion APK (`video.music.player.mediaplugin`) that gives **HorizonPlayer** full **`yt-dlp` + `FFmpeg`** support for 1,000+ sites and universal `.mp4` merging — while keeping the main **HorizonPlayer APK +0 MB heavier** and compatible with Android 10–16 (`targetSdk 36` W^X binary execution rules).

## Why a separate APK?
- Main **HorizonPlayer** stays lightweight, fast, and clean.
- Android 10+ blocks executing native binaries downloaded into `filesDir`, whereas executables packaged in a plugin APK's `jniLibs/` execute reliably.
- Both APKs are signed with the **same keystore**; HorizonPlayer verifies the plugin's SHA-256 signing certificate before binding over `Messenger` IPC (spoofed plugins are blocked).

## How to build & release
1. Open `plugin-mediaplugin/` as a standalone Gradle project (it is intentionally **not** included in the main repo's `settings.gradle.kts` so regular HorizonPlayer builds stay fast).
2. Configure the **same release keystore** used to sign HorizonPlayer so SHA-256 signature verification succeeds.
3. Build the plugin APK:
   ```bash
   gradle assembleRelease
   ```
4. Upload the signed APK to the GitHub Releases page of `Krishna1998/mpvHz-Player`.
5. In HorizonPlayer, open **Settings → Library & Storage → Downloader & Streaming → Media Extractor Plugin** to verify status and update `yt-dlp`.

## Protocol contract
Must match `app/src/main/java/app/video/player/domain/plugin/MediaExtractorPluginContract.kt`:
- Package: `video.music.player.mediaplugin` (debug: `.debug`)
- Service action: `video.music.player.action.MEDIA_EXTRACTOR_PLUGIN`
- IPC messages:
  - `MSG_GET_INFO (1)` → `MSG_INFO_RESULT (2)`
  - `MSG_RESOLVE_URL (10)` → `MSG_RESOLVE_RESULT (11)`
  - `MSG_DOWNLOAD (20)` → `MSG_DOWNLOAD_PROGRESS (21)` / `MSG_DOWNLOAD_DONE (22)`
  - `MSG_CANCEL_DOWNLOAD (23)`
  - `MSG_UPDATE_ENGINE (30)` → `MSG_UPDATE_RESULT (31)`
