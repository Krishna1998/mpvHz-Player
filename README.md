<div align="center">

<img src="app/src/main/assets/branding/aura_aperture_icon.svg" width="128" height="128" alt="Horizon Player" /><br>

# ✦ HORIZON PLAYER ✦

### `NEXT-GEN CINEMA • BIT-PERFECT HI-RES AUDIO • LIQUID GLASS`

[![Release](https://img.shields.io/github/v/release/Krishna1998/mpvHz-Player?style=for-the-badge&color=a855f7&labelColor=0b0914)](https://github.com/Krishna1998/mpvHz-Player/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Krishna1998/mpvHz-Player/total?style=for-the-badge&color=ec4899&labelColor=0b0914)](https://github.com/Krishna1998/mpvHz-Player/releases)
[![Stars](https://img.shields.io/github/stars/Krishna1998/mpvHz-Player?style=for-the-badge&color=eab308&labelColor=0b0914)](https://github.com/Krishna1998/mpvHz-Player/stargazers)
[![Android](https://img.shields.io/badge/Android-9.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white&labelColor=0b0914)](https://github.com/Krishna1998/mpvHz-Player/releases/latest)
[![Engine](https://img.shields.io/badge/Engine-mpv%20%2B%20Oboe%20C%2B%2B-6366f1?style=for-the-badge&labelColor=0b0914)](https://mpv.io/)
[![License](https://img.shields.io/badge/License-AGPL--3.0-8b5cf6?style=for-the-badge&labelColor=0b0914)](LICENSE)

[Download APK](https://github.com/Krishna1998/mpvHz-Player/releases/latest) • [Changelog](CHANGELOG.md)

</div>

---

## ⚡ Core Architecture

| Layer | Technology | Capability |
| :--- | :--- | :--- |
| **Video Engine** | `mpv` + `FFmpeg` | `HW+ Direct` decoding, 10-bit HDR with **Boost SDR to HDR** toggle, auto **Lua/JS Script Actions**, portrait & landscape PiP (`standard` Vulkan + GLES on Android 9.0+, `noVulkan` OpenGL ES-only on Android 8.0+) |
| **Renderer** | `libplacebo` | High-precision tone-mapping, custom GLSL shaders & reference color accuracy |
| **Bit-Perfect Audio** | `Oboe C++` (Exclusive MMAP) | Bypasses Android AudioFlinger resampling for raw USB DAC lossless output |
| **Audiophile DSP** | `15-Band Parametric EQ` | Native C++ & live **AutoEQ** headphone/IEM catalog (1-tap toggle in Audio Player `⋮` menu) |
| **Interface** | `7 Signature & Core Styles` | **Liquid Glass**, **Frosted Satin**, **Minimal Outline**, **Retro Arcade**, **Retro SNES** (+ Scanlines), **Neo-Brutal Pop** & **Void Dot-Red (OLED)** with **6 glowing nav styles**, **native tab swipe** & **pre-blurred wallpapers** |
| **Horizon Browser** | `WebView + Built-In Engines` | Focused **sniffer browser** with strengthened **Ad Blocker** (4 extra default lists), Incognito, History, multi-tab **close-all on exit**, always-visible sniffer icon (**Clear + Re-scan** + per-item dismiss), pure-Kotlin **HLS (`.m3u8`) / DASH (`.mpd`)** engines, background **HeadlessWebSniffer** resolver & lossless MKV muxer |
| **YouTube & SponsorBlock** | `InnerTube + BotGuard + Cipher + SponsorBlock` | Ad-free **YouTube** & **YouTube Music** hub up to **4K (2160p)** with Quick Picks, Liked Music, visual chapters, per-page Card/Grid/List layouts, pause/resume downloads with auto audio pairing & **Video ↔ Audio** switching |
| **Privacy & Vault** | `Biometric Vault` | Hardware-backed Secure Folder lock, HTTPS-enforced public network connections, 100% offline local playback, zero ads & zero telemetry |

---

## 📸 Visual Showcase

### 📱 Phone & Portrait Experience

| Home & Continue Watching | Music & Audio Pulsing | Hi-Res Audio Player |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home_hub.jpg" width="240" alt="Home Hub" /> | <img src="docs/screenshots/music_rail.jpg" width="240" alt="Music Rail" /> | <img src="docs/screenshots/audio_player.jpg" width="240" alt="Audio Player" /> |

| Real-Time Synced Lyrics | Movie Details & Episodes | Expressive Preferences |
| :---: | :---: | :---: |
| <img src="docs/screenshots/audio_lyrics.jpg" width="240" alt="Synced Lyrics" /> | <img src="docs/screenshots/movie_details.jpg" width="240" alt="Movie Details" /> | <img src="docs/screenshots/preferences.jpg" width="240" alt="Preferences" /> |

| YouTube Feed & MiniPlayer | YouTube Music & Song ID |
| :---: | :---: |
| <img src="docs/screenshots/youtube_subscriptions.jpg" width="240" alt="YouTube Subscriptions" /> | <img src="docs/screenshots/youtube_music.jpg" width="240" alt="YouTube Music" /> |

---

### 🖥️ Tablet & Landscape Studio

<div align="center">
  <em>3-Column Audio Studio • Movies Hub • Video Folders • Music Library • Liquid Glass Appearance • Player & About</em>
</div>

<br>

| Home Hub | Movies & Series | Video Folders |
| :---: | :---: | :---: |
| <img src="docs/screenshots/1.jpg" width="100%" alt="Tablet Home Hub" /> | <img src="docs/screenshots/2.jpg" width="100%" alt="Tablet Movies" /> | <img src="docs/screenshots/3.jpg" width="100%" alt="Tablet Folders" /> |

| Music Library | Appearance & Glass | 3-Column Audio Player |
| :---: | :---: | :---: |
| <img src="docs/screenshots/4.jpg" width="100%" alt="Tablet Music" /> | <img src="docs/screenshots/5.jpg" width="100%" alt="Tablet Appearance" /> | <img src="docs/screenshots/6.jpg" width="100%" alt="Tablet Audio Player" /> |

| Movie Details | Pro Video Player | About & Engine |
| :---: | :---: | :---: |
| <img src="docs/screenshots/7.jpg" width="100%" alt="Tablet Movie Details" /> | <img src="docs/screenshots/8.jpg" width="100%" alt="Tablet Video Player" /> | <img src="docs/screenshots/9.jpg" width="100%" alt="Tablet About" /> |

| Tablet YouTube Subscriptions | Tablet YouTube Music |
| :---: | :---: |
| <img src="docs/screenshots/tablet_youtube_subscriptions.jpg" width="100%" alt="Tablet YouTube Subscriptions" /> | <img src="docs/screenshots/tablet_youtube_music.jpg" width="100%" alt="Tablet YouTube Music" /> |

---

## ✨ Feature Matrix

- **🎧 Bit-Perfect USB DAC & Signal Path:**
  - Exclusive AAudio/MMAP native C++ output (`horizonplayer_audio`) with USB DAC userspace driver, strict **Accept-first** prompting (**5s countdown** & USB-DAC-only warning), **2-second disconnect cooldown dialog**, unified hardware volume restore, and bit-perfect mixer bypass.
  - Real-time **Signal Path** & hardware route inspection inside Audio Information and codec badges, plus **Audio Analysis & Spectrogram** (PCM peak/RMS/full-scale metrics, **Compare a file**, per-channel FFT spectrograms, and PNG export).
- **🎛️ Live AutoEQ, 15-Band PEQ & Clear Voice:**
  - Live **AutoEQ 15-band parametric EQ** (online searchable headphone/IEM catalog including parenthesized variants + `.txt` import, with quick toggle in the Audio Player `⋮` menu), **Headphone Crossfeed**, **Channel Balance**, quiet always-on **Gapless Playback**, and separate **1-Tap Clear Voice (Dialogue Focus)** for Video & Audio players.
- **🎵 Unified Music Hub, Portrait Player & Full Media Info:**
  - Edge-to-edge portrait audio player (with `Switch to Video`, `AutoEQ`, & full **`Media Info`** via `MediaInfoActivity` for local tracks in the `⋮` menu and Music Library long-press sheet), 3-column tablet landscape player, unified Music page with expandable spine deck & online artist photos, deck-matched **MiniPlayer** with flush divider, clean corner clipping, live progress & swipe gestures, waveform seekbar, **Audio Pulsing** spotlight, `.cue` sheet chapter parsing, **Edit Tags**, **Smart Playlists**, **Listening Insights**, **Car / Driving Mode**, **Android Auto**, A-B loop, sleep timer, and zero-blur embedded/online synced lyrics with per-letter wave animation, vertical LRC wipe, and translation.
- **🌐 Focused Sniffer Browser, Built-In HLS/DASH Engines & 1–32 Part Downloader:**
  - Streamlined **Horizon Browser** centered on video sniffing, **Ad Blocker** (with 4 extra default filter lists, full cosmetic injection & hosts/filter manager), **Incognito mode**, **History**, multi-tab management, and **close all tabs on exit**.
  - **Always-visible `SmartMediaSniffer`** icon (toolbar & floating mode) with **Clear + auto DOM Re-scan**, standalone **Re-scan** with per-tab iframe/MSE network replay, per-item **`✕`** dismiss, stronger DOM/iframe/resource scanning, HLS master URL + audio pairing, and **Video + Audio** / **Audio only** quality labels.
  - Dedicated **Streaming** & **Downloads** tabs featuring pure-Kotlin **HLS (`.m3u8`)** & **DASH (`.mpd`)** engines (AES-128-CBC, fMP4 init, byte ranges, parallel segments, atomic resume), invisible **`HeadlessWebSniffer`** background resolver, **1–32 part parallel HTTP `Range` downloader**, **Pause / Resume All**, queue/speed limits, Wi-Fi-only mode, **Rename**, social video resolver (**Reddit**, **Instagram**, **Facebook**, **TikTok**, **X/Twitter**, **Pinterest**), and lossless **MKV muxer**.
- **📺 Ad-Free YouTube Hub & Video ↔ Audio Switching:**
  - Dedicated **YouTube** tab (**Subscriptions**, **Music**, **Playlist**, **Saved** / **Disliked**, **History**, **Download**) featuring an integrated **YouTube Music** hub (**Quick Picks**, **Liked Music**, top-bar **Moods** icon, albums/playlists/artists, **Start Endless Radio**, **Skip Non-Music Intro/Outro**, **Swipe-to-Queue**, **Commute / Offline Queue Preloader**, **Instant Video ↔ Lyrics/Art Switch**, live search suggestions & Music Search), **Show description** ON/OFF toggle in YouTube settings, independent per-page **Grid / List / Card** layouts, floating corner video mini player, **Members only** badges, Watch Details with visual chapters, comments, VTT captions, **SponsorBlock** auto-skip, direct **Share**, in-player **Like / Dislike** controls, public storage downloads with resolution picker, **automatic missing-audio pairing** (no silent video-only downloads) & **Pause / Resume**, resilient cipher/PoToken recovery, and playback up to **4K (2160p)**.
  - Switch cleanly between **Video** and **Audio-Only** mode or pick video quality via top-right player controls and `InAppMusicPlayer`, with press-and-hold tooltips, smooth Next/Previous transitions, reliable detached queue advance, auto-pause on calls (even in PiP), and smart reopen into active YouTube playback.
- **🎬 Pro Video, Auto Script Actions, More Sheet & Movies Hub:**
  - Merged **Movies / Videos** browser with **series episode grouping**, **IMDb / TMDB** rating pills (Cinemeta), **poster-only grid**, synced Home posters, **split Home greeting & date stamp cards**, redesigned **Movie Details** (`360dp` hero header, light-theme title contrast fix, restored **video resolution chip**, **Cast & Crew**, clickable **File Details**, **Show/Hide format badges** toggle, **Share** in `⋮` menu).
  - **Full Island Dock**, **Ghost Pill**, & **Soft Squircle** video button styles, **Boost SDR to HDR** toggle, compact 3-row **More** sheet (**`Cast to TV`** first in a sliding pill strip + full **`Off | 1..6 | Console`** bar), **auto-discovered Lua/JS Script Actions** directly in **More** (no manual Custom Buttons needed), **OpenSubtitles REST API v1**, **Night Warm Tint**, **Dim Screen on Long Pause**, **Battery Saver** & **Always-Cool Thermal Mode**, **Custom Gesture Macros**, **Continue Watching** widget, and crisp SVG format badges.
- **🔮 7 Interface Styles, 120Hz Smoothness & Crash Hardening:**
  - **Core:** `Liquid Glass`, `Frosted Satin`, `Minimal Outline` · **Retro:** `Retro Arcade`, `Retro SNES` (with **Scanlines** toggle) · **Signature:** `Neo-Brutal Pop` & `Void Dot-Red (OLED)` (pure `#000000`, dashed blueprint borders, signal-red accents, monospace type).
  - **6 glowing navigation bar styles** with frosted glass blur & lag-free instant tap dispatch, restored native `HorizontalPager` tab swiping, smooth **Settings Search** navigation (zero-overhead targets & outward hint probing), pre-blurred daily online wallpapers (**Wallhaven**, **Bing**, **Picsum**), high-refresh-rate (`90Hz`/`120Hz`) scheduling, and hardened JSON metadata decoding & null-safety throughout.
- **🛡️ 100% Private:**
  - Biometric Secure Folder, no ads, no tracking, no analytics.

---

## 📦 Release Variants

| Flavor | Rendering Backend | Minimum Android | Best For |
| :--- | :--- | :--- | :--- |
| **`standard`** | Vulkan + OpenGL ES (`libmpv` + `libplacebo`) | **Android 9.0+** (API 28) | Modern phones & tablets (e.g., `arm64-v8a` devices) |
| **`noVulkan`** | OpenGL ES only (`mpvlib-no-vulkan`) | **Android 8.0+** (API 26) | Android 8.x devices, older GPUs & 32-bit `armeabi-v7a` car head units |

Both flavors share the exact same UI, YouTube/YouTube Music hub, synced lyrics, DSP, and bit-perfect USB DAC audio engine. Official releases publish **6 signed APKs**: `universal`, `arm64-v8a`, and `armeabi-v7a` for both `standard` and `no-vulkan` (plus manual `test_only` / `draft` / `publish` modes in GitHub Actions).

---

## 🛠️ Build from Source

```bash
# Standard (Vulkan + GLES, Android 9.0+)
./gradlew assembleStandardDebug
./gradlew assembleStandardRelease

# No-Vulkan (OpenGL ES-only, Android 8.0+)
./gradlew assembleNoVulkanDebug -PtargetAbi=armeabi-v7a
./gradlew assembleNoVulkanRelease -PtargetAbi=armeabi-v7a
```

---

## ⭐ Support the Project

<div align="center">

If you like **Horizon Player**, please consider giving the repository a **⭐ star** on GitHub — it really helps support ongoing development and helps more people discover the app!

[![Star on GitHub](https://img.shields.io/badge/Star%20Horizon%20Player-%E2%AD%90-eab308?style=for-the-badge&labelColor=0b0914&logo=github&logoColor=white)](https://github.com/Krishna1998/mpvHz-Player)

</div>

---

## 📄 License

Licensed under **AGPL-3.0**. See [LICENSE](LICENSE) for details.
