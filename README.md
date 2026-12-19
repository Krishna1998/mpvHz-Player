<div align="center">

<img src="app/src/main/assets/branding/aura_aperture_icon.svg" width="128" height="128" alt="Horizon Player" /><br>

# ✦ HORIZON PLAYER ✦

### `NEXT-GEN CINEMA • BIT-PERFECT HI-RES AUDIO • LIQUID GLASS`

[![Release](https://img.shields.io/github/v/release/Krishna1998/Horizon-Player?style=for-the-badge&color=a855f7&labelColor=0b0914)](https://github.com/Krishna1998/Horizon-Player/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Krishna1998/Horizon-Player/total?style=for-the-badge&color=ec4899&labelColor=0b0914)](https://github.com/Krishna1998/Horizon-Player/releases)
[![Stars](https://img.shields.io/github/stars/Krishna1998/Horizon-Player?style=for-the-badge&color=eab308&labelColor=0b0914)](https://github.com/Krishna1998/Horizon-Player/stargazers)
[![Android](https://img.shields.io/badge/Android-9.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white&labelColor=0b0914)](https://github.com/Krishna1998/Horizon-Player/releases/latest)
[![Engine](https://img.shields.io/badge/Engine-mpv%20%2B%20Oboe%20C%2B%2B-6366f1?style=for-the-badge&labelColor=0b0914)](https://mpv.io/)
[![License](https://img.shields.io/badge/License-AGPL--3.0-8b5cf6?style=for-the-badge&labelColor=0b0914)](LICENSE)

[Download APK](https://github.com/Krishna1998/Horizon-Player/releases/latest) • [Changelog](CHANGELOG.md)

</div>

---

## ⚡ Core Architecture

| Layer | Technology | Capability |
| :--- | :--- | :--- |
| **Video Engine** | `mpv` + `FFmpeg` | `HW+ Direct` decoding, 10-bit HDR, portrait & landscape PiP (`standard` Vulkan + GLES on Android 9.0+, `noVulkan` OpenGL ES-only on Android 8.0+) |
| **Renderer** | `libplacebo` | High-precision tone-mapping, custom GLSL shaders & reference color accuracy |
| **Bit-Perfect Audio** | `Oboe C++` (Exclusive MMAP) | Bypasses Android AudioFlinger resampling for raw USB DAC lossless output |
| **Audiophile DSP** | `15-Band Parametric EQ` | Native C++ PEQ + searchable **AutoEQ** headphone & IEM catalog |
| **Interface** | `Material 3 Expressive` | **Android 17 Frosted Depth** settings, **Liquid Glass**, rounded docked/floating nav & top bars, app-wide hold tooltips, OLED dark theme, high-refresh tablet UI |
| **YouTube & SponsorBlock** | `InnerTube + BotGuard + Cipher + SponsorBlock` | Ad-free **YouTube** & **YouTube Music** hub up to **4K (2160p)** with Quick Picks, Liked Music, visual chapters, per-page Card/Grid/List layouts, pause/resume downloads & **Video ↔ Audio** switching |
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
  - Exclusive AAudio/MMAP native C++ output (`horizonplayer_audio`) with USB DAC userspace driver, bit-perfect mixer bypass, and dedicated external USB DAC (`TYPE_USB_DEVICE`) auto-detection.
  - Real-time **Signal Path** & hardware route inspection inside Audio Information and codec badges, plus **Audio Analysis & Spectrogram** (PCM peak/RMS/full-scale metrics, **Compare a file**, per-channel FFT spectrograms, and PNG export).
- **🎛️ 15-Band Parametric EQ, Clear Voice & AutoEQ:**
  - Native C++ 15-band PEQ with target curve presets, **AutoEQ `.txt` parametric EQ import** & online searchable headphone/IEM catalog, **EBU R128 Loudnorm**, **Headphone Crossfeed**, **Channel Balance**, **Per-Output Audio Profiles**, and separate **1-Tap Clear Voice (Dialogue Focus)** for Video & Audio players.
- **🎵 Hi-Res Music & Synced Lyrics:**
  - 3-column tablet landscape player, spinning circular disc **MiniPlayer** with artwork crossfades, animated track transitions & swipe-to-dismiss, selectable **Currently Playing Indicator** styles (**Frosted Pill**, **Spinning Vinyl**, **Equalizer Chip**), waveform seekbar, **Audio Pulsing** spotlight, `.cue` sheet chapter parsing, **Edit Tags**, **Smart Playlists**, **Listening Insights**, **Car / Driving Mode**, **Android Auto**, A-B loop, sleep timer, and crisp zero-blur embedded/online synced lyrics with per-letter wave animation, vertical LRC wipe, borderless fading lyric strip, and translation.
- **📺 Ad-Free YouTube Hub & Video ↔ Audio Switching:**
  - Dedicated swipeable **YouTube** tab (**Subscriptions**, **Music**, **Playlist**, **Saved** / **Disliked**, **History**, **Download**) featuring an integrated **YouTube Music** hub (**Quick Picks**, **Liked Music**, mood chips, albums/playlists/artists, **Start Endless Radio**, **Skip Non-Music Intro/Outro**, **Swipe-to-Queue**, **Commute / Offline Queue Preloader**, **Instant Video ↔ Lyrics/Art Switch**, live search suggestions & Music Search), independent per-page **Grid / List / Card** layouts, auto-hiding/auto-revealing top bar, configurable YouTube back button & Back-to-close-app focus mode, account subscription & playlist sync, sticky channel-specific **Video / Playlist** views + **Clear Subscriptions**, **Members only** video badges, Watch Details with visual chapters, comments, VTT captions, **SponsorBlock** auto-skip, direct **Share**, in-player **Like / Dislike** recommendation controls (with accidental-tap confirmation), public storage downloads with resolution picker, direct-stream fallback, and **Pause / Resume**, resilient cipher/PoToken stream resolution, and playback up to **4K (2160p)** via a bounded-range loopback proxy.
  - Switch cleanly between **Video** and **Audio-Only** mode or pick video quality via top-right player controls and `InAppMusicPlayer`, with press-and-hold tooltips across controls, smooth Next/Previous track transitions, reliable detached queue advance, auto-pause on incoming/outgoing calls (even in PiP), and smart reopen directly into YouTube playback when active in the background.
- **🎬 Pro Video, Subtitles & Movies Hub:**
  - Merged **Movies / Videos** browser (swipeable Folders & All Videos) alongside **Music** and **YouTube** tabs, **OpenSubtitles REST API v1** search & download, **Night Warm Tint**, **Dim Screen on Long Pause**, **Battery Saver** & **Always-Cool Thermal Mode** (pausing heavy shaders & switching Video/Audio playback to the lowest supported display refresh rate), **Custom Gesture Macros**, **Continue Watching** home-screen widget, merged series episode sheets, instant Movie Details with TMDB episode thumbnails/descriptions, **Cinemeta** fallback, watched indicators, and crisp SVG format badges (`MP4`, `H.265`, `AV1`, `10-BIT`, `5.1`, `SRT`).
- **🌐 Network, DLNA Casting & Media Servers:**
  - Zero-dependency **DLNA / UPnP TV & Speaker Casting**, plus direct streaming from SMB, FTP, WebDAV, and custom URLs (HTTPS-enforced for non-local/public servers).
- **🔮 Liquid Glass & Tablet Smoothness:**
  - Floating & Full Docked navigation bar styles with per-tab glow, matching frosted translucent top & bottom bars across sub-category strips, **Android 17 Frosted Depth** preference UI, native high-refresh-rate (`90Hz`/`120Hz`) UI scheduling, reduced-motion-aware `AnimatedContent`/`Crossfade`/list-item transitions, non-blocking inline toast overlays, OLED dark theme, squircle iconography, and responsive gesture controls.
- **🛡️ 100% Private:**
  - Biometric Secure Folder, no ads, no tracking, no analytics.

---

## 📦 Release Variants

| Flavor | Rendering Backend | Minimum Android | Best For |
| :--- | :--- | :--- | :--- |
| **`standard`** | Vulkan + OpenGL ES (`libmpv` + `libplacebo`) | **Android 9.0+** (API 28) | Modern phones & tablets (e.g., `arm64-v8a` devices) |
| **`noVulkan`** | OpenGL ES only (`mpvlib-no-vulkan`) | **Android 8.0+** (API 26) | Android 8.x devices, older GPUs & 32-bit `armeabi-v7a` car head units |

Both flavors share the exact same UI, YouTube/YouTube Music hub, synced lyrics, DSP, and bit-perfect USB DAC audio engine.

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

## 📄 License

Licensed under **AGPL-3.0**. See [LICENSE](LICENSE) for details.
