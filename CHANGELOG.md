# Changelog

These notes are written in plain English and focus on what changed for real use.

## 1.6.0

### 🎨 7 Refined Interface Styles & Void Dot-Red (OLED)
- **Clean 3-Group Style Picker:** Streamlined **Settings → Surface interface style** into 7 polished presets across **Core** (**Liquid Glass**, **Frosted Satin**, **Minimal Outline**), **Retro** (**Retro Arcade**, **Retro SNES** with an on/off **Retro Scanlines** toggle & strength outside players), and **Signature** (**Neo-Brutal Pop** and **Void Dot-Red (OLED)**).
- **Void Dot-Red (OLED):** Added a signature pure-black OLED interface featuring dashed blueprint borders, signal-red accents, monospace typography, hollow icon rings, and consistent border/button styling across Settings, Home, Video, and Audio players (no unintended glass bleed).
- **Daily Online Wallpapers & Greetings:** Added free daily online wallpapers (**Wallhaven**, **Bing**, **Picsum**) with category choices, border customization, and dismissible **Daily Greeting & Indian Festival Wishes** banners on Home.

### 🧭 120Hz Motion, Split Islands Chrome & Decluttered Settings
- **Slim Hairline Pill Navigation & Jelly Motion:** Added the **Slim Hairline Pill** navigation bar with 120Hz GPU-accelerated jelly bounce physics on taps and drags, smooth **Split Islands** top bar with dropdown sub-category switching, and GPU press feedback across action buttons, chips, and Mini Player controls.
- **Unified Music Page & Home Series Grouping:** Consolidated Music into a single clean page with an expandable spine deck and online artist photos, grouped series episodes into single cards on the Home **Movies** rail, moved YouTube Music **Moods** into the top bar, disabled accidental sub-category swipes on Movies/Stream/YouTube, and removed redundant episode count / `NEW` badges once opened.
- **Reorganized Settings & Expanded Search:** Removed duplicate/unused rows (**Downloader & Streaming** duplicate, **Show Music Tab in Library**, **Settings screen style**, **Sub-category bar style**, unused `input.conf` cards, and redundant audio toggles), kept **Gapless Playback** enabled quietly in the background, aligned the **About** and **Update** screens, and expanded **Settings Search**.

### 🌐 Horizon Browser, Ad Blocker & Smarter Video Finder
- **Horizon Browser (Full Tabbed Browser):** Added **Horizon Browser**, a built-in tabbed browser with full-screen settings, instant-open address bar keyboard, dedicated **Back / Forward** buttons (returns to Speed Dial before closing), working **Clear All**, and an option to close tabs on exit.
- **Built-In Ad Blocker & Tools:** Added a full-screen hosts/filter list manager with auto-updates, **Hide Element**, **Page Grabber**, in-page **Translate Page** (works directly on Reddit and Shadow-DOM sites without proxy failures), **QR Scanner** shortcut, per-site **Desktop / Dark mode** toggles, **Open in External Browser**, and an auto-hiding loading bar.
- **Per-Page SmartMediaSniffer:** Reset sniffed streams cleanly per page navigation (including SPA transitions like Reddit) so old video links never carry over, filtered out junk/silent clips, preserved **HLS master URLs + audio pairing** for Reddit and all sites, and added clear **Video + Audio** / **Audio only** quality labels.

### ⬇️ 1–32 Part Parallel Downloader & Social Links
- **Dedicated Streaming & Downloads Tabs:** Split **Online Streaming** into **Streaming** and **Downloads** tabs powered by a **1–32 part** parallel HTTP `Range` downloader with per-segment retry, adaptive concurrency, live speed/ETA/drop recovery, **Pause / Resume All**, queue/speed limits, Wi-Fi-only mode, **Rename**, and easy delete for failed items.
- **Social Video Resolver & Lossless MKV Muxer:** Supports public links from **Reddit**, **Instagram**, **Facebook**, **TikTok**, **X/Twitter**, and **Pinterest** with quality pickers, automatic audio/video muxing, a pure-Kotlin lossless **MKV muxer**, and optional companion helper plugin controls.

### 🎧 Portrait Audio Player, Live AutoEQ & Safer USB DAC
- **Redesigned Audio Player:** Refreshed the portrait audio player with an edge-to-edge cover layout, rounded pill/circular playback buttons, auto-hiding top bar, aligned lyrics/favorite/queue row, updated SVG format badges, and moved **Switch to Video** and **AutoEQ** toggle directly into the `⋮` 3-dot menu.
- **Live AutoEQ (15-Band Parametric EQ):** Fixed parenthesized AutoEQ headphone/IEM links (such as `KZ Castor (off-off-off-off)`) and applied AutoEQ + equalizer preamp filters live inside `PlaybackSession` across all audio tracks (automatically disabling Bit-Perfect when turned ON).
- **Safer Bit-Perfect USB DAC & Unplug Cooldown:** Enforced strict **Accept-first** prompting (with a clear USB-DAC-only warning and **5s countdown** on Accept), fixed dual-output (speaker + DAC) and post-pause audio races, checked USB permission before switching from the 3-dot menu, unified hardware volume restore, added a **2-second blockable disconnect cooldown dialog** (fires immediately even when the USB stream hits `ENODEV` before Android's detach broadcast), and prevented false unplug pauses on app resume.

### 📺 YouTube & YouTube Music
- **Cleaner Browsing & Controls:** Added a **Show description** ON/OFF toggle in YouTube settings, moved **Moods** inline to the top bar, stabilized **Subscriptions** reloads and merging, removed the Music hero banner, added a floating corner video mini player, quality picker, and safer swipe navigation.

### 🛡️ App-Wide Stability & Crash Hardening
- **Duplicate Key & Race Fixes:** Eliminated duplicate `LazyColumn` / `LazyRow` / `LazyVerticalGrid` key crashes across the **SmartMediaSniffer** (`Detected Media` / `Page Resources`), Home, Movies, Playlists, Audio chapters, Network Browser, Custom Themes, Folders, and Control Layout Editor.
- **Null-Safety & Intent Hardening:** Removed unsafe force-unwraps (`!!`) across audio spectrogram analysis, Xtream IPTV URLs, Wyzie cache (`@Volatile`), M3U parsing, `PlaybackSession`, `PlayerControls`, `AudioPlayerControls`, `MiniPlayer`, `CinematicHorizonHub`, `MoviesTabContent`, dialogs, and `AppIcon`, and wrapped unguarded `startActivity` / `unregisterReceiver` calls with safe fallbacks.
- **Speed, Thermals & Defaults:** Improved speed-up buffering, horizontal swipe-to-seek, hardware decoder picker, and **Always-Cool Thermal Mode** (disables heavy blur in players). Updated defaults: **Swipe between main tabs** and **Auto-skip intro / outro** default **OFF**, and **Auto-clean cache** lives in **Settings → Advanced**.

## 1.5.9

### 🎧 USB DAC & Audio Fixes
- **Dedicated USB DAC Auto-Detection:** Restricted `UsbDacMonitor` to `AudioDeviceInfo.TYPE_USB_DEVICE` only so normal USB-C earphones and adapters (`TYPE_USB_HEADSET`) no longer auto-enable **Bit-Perfect Audio**, and persisted `bitPerfectAutoEnabled` so Bit-Perfect resets cleanly on startup if the DAC was unplugged while the app was closed.
- **Clear Voice Bit-Perfect Toast Hint:** Updated `PlayerViewModel.setClearVoiceEnabled()` and `AudioTracksSheet` to always show a `Toast` hint (`"Disable Bit-Perfect Audio to use Clear Voice"`) when Clear Voice is blocked by Bit-Perfect Mode or toggled ON/OFF.

### 🛠️ Build & CI
- **Unified NDK Version:** Pinned `ndkVersion = "28.0.13004108"` in `audio/decent-usb-audio-driver/build.gradle.kts` to match `:app` and prevent duplicate NDK downloads in CI.

## 1.5.8

### 🎧 Audio Analysis & Spectrogram
- **Audio Analysis & Spectrogram:** Added full PCM decoding and FFT frequency analysis (`AudioSpectrogramAnalyzer`) inside **Audio information** (`AudioPropertiesSheet`), featuring **Analyze audio**, **Compare a file**, **Sample peak / RMS / Peak-to-RMS / Full-scale sample count**, per-channel **Spectrogram** tabs (`Channel 1` / `Channel 2`), **Save spectrogram** (PNG to `Pictures/HorizonPlayer`), precomputed FFT lookup tables, and smooth spring/crossfade animations.

### 🎬 Video Player, Battery, Thermals & Refresh Rate
- **Battery Saver & Always-Cool Thermal Mode:** Fixed `batterySaver` state conflicts with `autoBatterySaver` and manual toggles, added **Always-Cool Thermal Mode** (default OFF in **Settings → Decoder**) with continuous `ThermalMonitor` protection, paused `glsl-shaders`, disabled `dither-depth` / `temporal-dither`, set `tone-mapping=clip`, capped `vd-lavc-threads=2`, fixed `demuxer-readahead-secs` (`10s`), and added reliable `Toast` hints when toggling Battery Saver or Always-Cool Thermal Mode.
- **Lowest Display Refresh Rate in Player:** Automatically switches Video Mode and Audio Mode (`PlayerActivity`) to the lowest supported display refresh rate (e.g. `60 Hz` instead of `120 Hz`) using `CHANGE_FRAME_RATE_ALWAYS` on Android 12+ and `preferredDisplayModeId`, while keeping `120 Hz` in `MainActivity` browsing.
- **Keep-Screen-On Reliability Fix:** Updated `PlayerActivity.updateKeepScreenOn()` to set both `player.keepScreenOn` and `FLAG_KEEP_SCREEN_ON`, verify the live `PlaybackSession` pause state, and re-sync on resume, window focus, and PiP transitions so devices do not auto-lock while watching movies.
- **Night Warm Tint & Dim Screen on Long Pause:** Added **Night Warm Tint** (eye-comfort warm amber overlay) and **Dim Screen on Long Pause** (hides controls and dims to an OLED-friendly overlay after 15s while paused) in the player **More** sheet.
- **Performance, Animations & Cleanup:** Offloaded DAC/hardware route probing (`PlaybackFormatBadgeRow`) to `Dispatchers.IO`, removed `runBlocking` in `SongPlayCountTracker`, added `AnimatedContent` / `animateContentSize` to `PlaybackMediaInfoSheet` and `PlaybackFormatBadgeRow`, resolved Kotlin compilation warnings, and completely removed Motion Smoothing and Per-Folder Playback Rules.

### 📺 YouTube
- **Members-Only Video Badge:** Added `Members only` badge detection (`metadataBadgeRenderer`, `thumbnailBadgeViewModel`, and `lockupMetadataViewModel` `metadataRows` `badgeViewModel`) and `YouTubeMembersOnlyBadge` tags across YouTube cards, rows, and detail sheets.

## 1.5.7

### 🎧 Audio & Music Library
- **1-Tap Clear Voice (Dialogue Focus — Separate Video & Audio):** Added independent 1-tap **Clear Voice (Dialogue Focus)** toggles for Video Player (`video_clear_voice_enabled`) and Audio Player (`audio_clear_voice_enabled`) in the player **More** sheet, **Audio** sheet, and **Settings → Audio**, focusing on the speech band (`280 Hz – 6.5 kHz`) with vocal presence boost and dialogue compression (automatically bypassed in **Bit-Perfect Audio** mode).
- **Loudnorm, Crossfeed, Balance & AutoEQ:** Added gapless playback, EBU R128 loudness normalization (`loudnorm`), headphone crossfeed, channel balance (managed cleanly in `PlaybackSession`), AutoEQ `.txt` parametric EQ import, per-output audio profiles, and `af` filter-graph deduplication to avoid audible hiccups.
- **Cue Sheets, Tag Editor, Smart Playlists & Insights:** Added `.cue` sheet chapter parsing (including `content://` URI resolution and chapter badges), **Edit Tags** on single-song selection in Songs/Favorites (persisted via `SongTagOverrides`), smart playlists, and a Music Listening Insights stats card.

### 🎬 Video Player, Subtitles, Casting & Polish
- **OpenSubtitles REST API v1:** Added built-in OpenSubtitles search, download, and API key settings.
- **DLNA / UPnP Casting:** Added zero-dependency DLNA/UPnP discovery (with multicast permissions, Wi-Fi lock, and interface binding) and media casting from both Video and Audio players.
- **Car Mode, Gesture Macros & Widget:** Added **Car / Driving Mode** (with smooth reduced-motion-aware `AnimatedVisibility`), custom gesture macros, a **Continue Watching** home-screen widget, encrypted backup/restore, and Android Auto support.
- **Equalizer UI & Animation Fixes:** Fixed overlapping text/chips in `EqualizerSheet` **Tone** and **Bands** tabs, and added smooth `animateContentSize` / `AnimatedVisibility` transitions across `MoreSheet`, `DlnaCastDialog`, `EqualizerSheet`, and `AudioPlayerControls`.

### 📺 YouTube & Stream Reliability
- **Endless Radio, Swipe-to-Queue & Commute Cache:** Added **Start Endless Radio** (`RD...` Mix queue) in YouTube and YouTube Music, **Skip Non-Music Intro/Outro** (`music_offtopic`), zero-relayout **Swipe-to-Queue** (`Play Next` / `Add to Queue`), **Instant Switch: Video ↔ Lyrics/Art**, and **Commute / Offline Queue Preloader**.
- **Playback & Stream Fixes:** Restored inline HLS `#EXT-X-MEDIA` variants so live YouTube streams include audio, prevented live streams from auto-closing on live-edge EOF, fixed direct/redirected online stream link playback, fixed YouTube Music HTTP 403 chunking with JioSaavn fallback and verification troubleshooting hints, updated `mpvlib` to `1.1.11.5`, and guarded `onActivityResult` against null system `Bundle` NPEs.

## 1.5.6

### 🐛 Bug Fixes
- **Android 8.x `AnimatedImageDrawable` Crash Fix:** Changed `rememberMotionArtworkDrawable` and `MotionArtworkImage` to use `Drawable` instead of `AnimatedImageDrawable` in their signatures, and isolated `ImageDecoder` / `AnimatedImageDrawable` inside a `@RequiresApi(Build.VERSION_CODES.P)` helper (`MotionArtworkApi28`) so ART on Android 8.0/8.1 (API 26–27) no longer throws `NoClassDefFoundError`.

### 📚 Docs & Website
- Updated `README.md` and the GitHub Pages website (`docs/index.html`) with the `standard` (Vulkan + GLES, Android 9.0+) vs `noVulkan` (OpenGL ES, Android 8.0+) release variants, dedicated No-Vulkan download card, and separate standard/no-vulkan GitHub release asset matching.

## 1.5.5

### ✨ Compatibility & Releases
- **No-Vulkan (`noVulkan`) Flavor for Android 8.x:** Added an OpenGL ES-only `noVulkan` product flavor (`minSdk = 26`, using `mpvlib-no-vulkan:1.1.8.9`) that removes Vulkan 1.1 symbols (such as `vkGetPhysicalDeviceQueueFamilyProperties2`) so older Android 8.0/8.1 devices (including 32-bit `armeabi-v7a` head units) run cleanly without linker crashes.
- **Vulkan-Enabled (`standard`) Android 9.0+ Guardrails:** Raised `standard` flavor `minSdk` to `28` (Android 9.0+), guarded `FastThumbnails` against `LinkageError`, and updated the README badge to `Android 9.0+`.
- **Dual-Flavor CI & Release Builds:** Updated GitHub Actions CI and release workflows to build and publish both `standard` (Vulkan) and `no-vulkan` (OpenGL ES) APKs across `universal`, `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`.

## 1.5.4

### 🐛 Bug Fixes
- **YouTube Download Direct-Stream Fallback:** Bypassed HLS-only cached and fast-path (`VISIONOS`) stream results when resolving YouTube downloads (`openDownloadPicker`, `quickDownloadVideo`, and `YouTubePlayerDownloadController`) so resolution falls back to PoToken, authenticated, `ANDROID_VR`, `WEB`, and mirror clients for direct downloadable MP4/WebM/audio streams.
- **Downloaded Video Playback Crash Fix:** Added `Intent.FLAG_ACTIVITY_NEW_TASK` in `MediaUtils` (`startPlayerActivity`, `playFiles`, and `shareVideos`) whenever `context` is not an `Activity`, fixing the `AndroidRuntimeException` crash when launching downloaded YouTube videos or sharing from non-Activity contexts.

## 1.5.3

### 🎵 Lyrics Rendering & Sync Fixes
- **Zero-Blur Lyrics & Letter-Wave Karaoke:** Replaced inactive-line blur in `LyricsView` with a crisp opacity and scale hierarchy, added a per-glyph Letter Wave lift/scale/fill renderer (`LyricsWaveRenderer`) for word-synced lyrics, and added a smooth vertical descending gradient wipe for line-synced LRC lines.
- **Borderless Audio Lyric Strip & Sync Lock:** Updated `AudioPlayerControls` to use a borderless, horizontally edge-faded karaoke strip with `WaveKaraokeLineText`, removed the forward-only `maxOf` clock lock in `rememberSmoothedPositionMs`, and derived the active line cursor directly from the smoothed playback clock so line switches and word fills stay in sync.

### 🎧 Audio Player, USB DAC & Media Controls
- **USB DAC Userspace Driver & Mixer Bypass:** Added a USB DAC userspace driver, bit-perfect mixer bypass, and direct audio output fixes.
- **Audio Player Layout & Dynamic Island Close Slot:** Consolidated secondary Audio Player actions into a three-dot menu, refined cover art fade, Now Playing pill, Queue/Lyrics button placement, and an animated dynamic Sleep Timer pill, and reserved Previous/Next `MediaSession` transport slots so the Close (`✕`) button stays on the right side of media controls.
- **Updated Defaults:** Set default navigation bar style to **Full Navigation Bar (Glow)**, default video seekbar style to **Thick**, and **YouTube back button & Back to close app** to **Off**.

### 📺 YouTube Hub & Stream Recovery
- **Open YouTube Links by Default:** Added `ACTION_VIEW` deep-link filters on `PlayerActivity` for `youtube.com`, `www.youtube.com`, `m.youtube.com`, `music.youtube.com`, `youtu.be`, and `youtube-nocookie.com` so external YouTube links can open directly in the app.
- **Subscriptions Picker Sheet & Unsubscribe:** Replaced the horizontal Subscriptions channel strip with a top-bar **Subscriptions** button that opens a searchable bottom sheet with **All Subscriptions**, animated channel rows (`animateItem`), and one-tap **Unsubscribe** buttons.
- **403 Stream Recovery, Animations & UI Refinements:** Added YouTube HTTP 403 stream recovery, moved YouTube Playlist actions into an always-visible FAB menu, removed the YouTube entry confirmation dialog, disabled sub-category swipe gestures with directional slide/fade transitions and animated filter headers, and restricted video Share to YouTube items.

## 1.5.2

### 🐛 Bug Fixes & Playlist Improvements
- **MediaSession Track Title Protection:** Prevented opaque stream/hash `media-title` values from overwriting the actual track title in `MediaSession`.
- **Playlists Tab FAB:** Always show the Playlists tab floating action button even when the Quick Play FAB is disabled.
- **Offline Audio Playlist Import/Export:** Added M3U/M3U8 and JSON playlist import/export support to the offline audio player.

## 1.5.1

### 🐛 Play/Pause & Touch Responsiveness Fixes
- **Non-Blocking Inline Toasts:** Replaced `com.dokar.sonner.Toaster` in `AppToastHost` with an inline bottom-center overlay so switching between Video and Audio modes (or showing any toast) no longer opens a full-screen `Pop-Up Window` that intercepts taps and gestures for ~3.7 seconds.
- **Reliable Play/Pause & Gestures:** Moved `PlayerViewModel.pauseUnpause()` off the shared single-threaded `playbackStateDispatcher` onto `Dispatchers.IO` so Play/Pause and double-tap actions never stall behind background playback state work, and disabled tooltips inside `AudioPlayerControls` (`LocalAppTooltipsEnabled = false`) alongside `PlayerControls` and `LiquidButton` tap-handling fixes.

### ⚡ Compose UI & Scroll Smoothness
- **Reduced Recomposition Scope:** Read `PlayerControls` overlay/vignette fade states inside `graphicsLayer` / `drawBehind`, moved `GestureHandler` `time-pos`/`duration`/volume/brightness reads inside gesture loops (and removed `isVerticalGestureActive` from `pointerInput` keys), isolated `MiniPlayer` audiobook elapsed-time reads, and moved `CinematicHorizonHub` VU meter updates into `Canvas`.
- **Zero-Relayout Swipes & Cached Brushes:** Replaced `.offset` / `.absoluteOffset` with `.graphicsLayer { translationX = ... }` in `AudioPlayerControls`, `MiniPlayer`, and `HeroSpotlightCard`; hoisted/cached gradient `Brush`es and shapes in `CardOverlay`, `MainScreen`, `AudioPlayerControls`, and `AppToastHost`; added `contentType` across `MusicLibraryContent` and `UpNextPlaylistContent`; and replaced O(N) `savedVideos.any` scans in `YouTubeTabScreen` playlist details with a `HashSet`.

### ✨ Added Missing Area Animations (Reduced-Motion Aware)
- **Browser & Lists:** Added `AnimatedVisibility` to `AppToastHost` toasts, `ExpandableCard` bodies, and `PlaylistDetailScreen` FAB / M3U filter row; added `Crossfade` for `MainTab.MUSIC` provider switching, `YouTubeViewMode` switching, and `BentoMediaThumbnail` loading; wired `appPressFeedback` onto `FloatingSearchButton`, non-glass `CustomControlButton`, and `MusicLibraryContent` grid cards; and added `mediaItemMotion()` to `CinematicHorizonHub` rails, `YouTubeTabScreen`, `PlaylistDetailScreen`, and `MusicLibraryContent` carousel/detail sheets.
- **Player & Sheets:** Added `AnimatedContent` transitions for `AudioPlayerControls` in-place lyrics/artwork switching, `DualPaneSidePanel` tabs, and `EqualizerSheet` mode switching; enabled `Modifier.animateItem()` in `UpNextPlaylistContent`; and gated `AmbientSheet`, `PostProcessingSheet`, `AudioPlayerControls`, and `YouTubeTabScreen` `topBarReveal` transitions with `AppMotion.shouldReduceMotion()` / `playerReducedMotion()`.

## 1.5.0

### 🎵 YouTube Music Recognition & High-Quality Audio
- **Built-In Music Recognition (Identify Song):** Added Shazam-style acoustic audio fingerprinting (`YouTubeMusicRecognizer`) directly inside YouTube Music from the top bar and search bar (`GraphicEq`), featuring animated state transitions, staggered pulsing microphone waves, widened match dialog with cover art + track details, one-tap YouTube Music playback, and zero-allocation STFT peak spreading.
- **JioSaavn 320 kbps Audio Toggle:** Added a **JioSaavn 320 kbps audio (YouTube Music)** option in YouTube Settings that matches YouTube Music tracks against JioSaavn for 320 kbps AAC playback (with strict title, artist, duration, and qualifier checks, bounded TTL caching, and upcoming-queue prefetching) and automatically falls back to YouTube if unavailable.
- **High-Quality YouTube Audio Without Premium:** Added a **High quality YouTube audio (Opus)** option (enabled by default) in YouTube Settings that prioritizes YouTube's highest-bitrate Opus streams (probing `ANDROID_VR` when needed) instead of defaulting to 128 kbps AAC.
- **Liquid Glass MiniPlayer, Tablet Controls & Compact Channels:** Updated the floating `MiniPlayer` bar to match the floating navigation bar's width, reduced mobile vertical gap, and Liquid Glass refraction/rim, fixed landscape/tablet side-by-side placement without navbar overlap, added a frosted tablet transport pill (`Previous` / progress-ring `Play/Pause` / `Next` + `Close`), compacted the Subscriptions channel pills, and simplified **Playlist** / **Download** headers.

### 📺 YouTube Chapters, Downloads & Subscriptions
- **YouTube Chapters & Watch Sheet Upgrades:** Added visual YouTube **Chapters** support in Watch Details (`YouTubeChaptersCard`) and the player Chapters sheet with direct chapter jump-to-play, plus full chapter hydration during playback handoff.
- **Per-Page View Modes & Redesigned Vaults:** Made **Grid**, **List**, and **Card** layout modes independent per YouTube category (**Subscriptions**, **Playlist**, **Saved**, **History**, **Download**), redesigned **Playlist Vault** and **Offline Downloads**, added **Card** mode for Playlists, and restored the **Play next** (`+`) queue action on YouTube Music rows.
- **Download Resolution Picker & Pause/Resume:** Added a direct quality/resolution picker popup when tapping the download button on video cards, plus **Pause / Resume** controls for active YouTube downloads.
- **Sticky Subscriptions Strip & Clear Subscriptions:** Fixed the Subscriptions channel bar jumping back to `All` when filtering a channel (keeping it mounted during loading/errors alongside a one-tap **All** pill), and added a **Clear Subscriptions** button with confirmation inside **YouTube Options**.

### 💬 Subtitles & YouTube Playback
- **Disable YouTube Subtitles Toggle:** Added a **Disable YouTube subtitles** switch in **YouTube Options** to keep YouTube subtitles turned off by default while keeping caption tracks attached so you can still turn them on manually from the player's **Subtitles** sheet (preserving manual selections across pause/resume).
- **Tighter Subtitle Line Spacing & Slider:** Tightened the default vertical gap between wrapped subtitle lines (`sub-line-spacing` default `-8`), added a live **Line spacing** slider (`-40` to `+40`) in **Subtitle Settings → Typography** (respecting `mpv.conf` overrides and typography Reset), and stripped spurious blank/invisible spacer lines from YouTube VTT/XML subtitle cues.

### 🧭 Press-and-Hold Tooltips & UI Fixes
- **App-Wide Hold Tooltips:** Added press-and-hold tooltip bubbles across player controls, top bars, sheets, and library screens showing what each button taps and long-presses do.
- **Audio Player Bar Layout & Control Cleanup:** Fixed `TooltipBox` layout weight forwarding so **Repeat**, **Speed**, **Sleep Timer**, **Next**, and **Dislike** stay balanced inside `AudioPlayerControls` (both local and YouTube audio), removed the duplicate inline chapter pill in video controls, and removed the **Lyrics** button from the video player's **More** sheet.

### ⚡ Stream Resolution, Bit-Perfect Audio & Optimization
- **Resilient YouTube Stream Resolution:** Added `base.js` `signatureTimestamp`/`signatureCipher` decoding (`YouTubePlayerCipherHelper`), `&pot=` PoToken propagation onto CDN URLs, `WEB_EMBEDDED_PLAYER` / Safari HLS / `ANDROID_VR` fallbacks, and stale session/PoToken reset on **Retry** after network verification checks.
- **Bit-Perfect USB DAC & Network Hardening:** Added dynamic PCM format-change handling in `BitPerfectLocalAudioPlayer`, clean USB DAC auto-enable/disable tracking in `UsbDacMonitor`, strict HTTPS enforcement for non-local/public servers (`ServerUrlUtils` / `SharedHttpClient`), stricter range validation & FIFO eviction in `YouTubeStreamProxy`, and foreground-service startup timing fixes.
- **Speed, Memory & UI Smoothness:** Replaced chunked avatar fetch barriers with concurrent semaphore streaming, enabled compact JSON persistence (`encodeDefaults = false`), skipped redundant disk cache sorting under budget, added Compose `contentType` and shape memoization across YouTube Music/Playlist feeds, and added a resume cooldown to background storage scans.

## 1.4.4

### 🐛 UI & Accidental-Touch Fixes
- **Dislike Confirmation Prompt:** Added a **Dislike track?** confirmation dialog in `InAppMusicPlayer` when disliking a track so accidental taps next to the **Next** button won't immediately dislike and skip the song (tapping an already-disliked track still undoes the dislike directly).
- **Tighter YouTube Music Mood-Chip Spacing:** Removed the extra blank gap between the YouTube Music mood filter chips and the **Liked music** / home shelves and tightened chip vertical spacing.

## 1.4.3

### 🐛 Playback, Call & Queue Fixes
- **Reliable Auto-Pause on Calls (Foreground, PiP & Background):** Fixed Picture-in-Picture sessions ignoring `AUDIOFOCUS_LOSS_TRANSIENT` as a detached-service handoff, attached `PlaybackCallMonitor` immediately on cold player launch, and expanded zero-permission call detection (`AudioPlaybackCallback` voice/ringtone streams and communication-device updates alongside `OnModeChangedListener`) so YouTube Music, YouTube Video, and local media pause cleanly when making or receiving calls.
- **Queue Advance & Unique List Keys:** Preserved background/detached queue auto-advance cleanly and matched playlist queue updates by `queueEntryId` to prevent duplicate `LazyColumn` key crashes.
- **Cleaner Portrait Transport Controls:** Placed YouTube Like/Dislike controls beside Previous/Next skip controls and expanded portrait button sizes with tighter horizontal spacing for easier one-handed control.

### 🎵 YouTube Music, Search & Library
- **Like/Dislike Controls & Disliked Section:** Added YouTube Music like/dislike recommendation actions directly inside `InAppMusicPlayer`, routed YouTube likes/playlists cleanly into the YouTube tab, and added a **Disliked** filter next to **Saved** so disliked tracks can be viewed and restored anytime.
- **Live Search Suggestions:** Added real-time search suggestions in the YouTube search bar.

### ⚡ Memory, Battery & Network Optimization
- **Efficiency & Scroll Pass:** Reduced bitmap/image memory usage and background battery wakeups, optimized options-sheet and feed scrolling, streamlined YouTube network & stream proxy paths, and trimmed unused bundled shader/icon assets for a smaller APK.

## 1.4.2

### 📺 YouTube Watch Sheet Polish
- **Share Button in Video Watch Sheet:** Replaced the **Ad-Free Stream** / SponsorBlock status pill in `YouTubeWatchSheet` with a direct **Share** pill button alongside **Save**, **Playlist**, and **Download**, letting you share YouTube video links straight from the Watch Details sheet (while SponsorBlock auto-skip continues running seamlessly during playback).

## 1.4.1

### 🐛 UI Bug Fixes
- **Removed Duplicate Landscape Share & Download Buttons:** Fixed the landscape player bottom-right row re-adding automatic unconfigured buttons (such as **Share** and **Download**) that were already shown in the top-right bar, keeping each quick action in a single place.
- **Cleaner Floating Disc MiniPlayer:** Removed the extra floating **Switch to Video** circle button next to the compact circular disc `MiniPlayer`, leaving just the clean spinning artwork disc (while keeping Video ↔ Audio switching inside the player controls and `InAppMusicPlayer`).

## 1.4.0

### 🎵 YouTube Music Hub
- **Full YouTube Music Browsing:** Added a dedicated InnerTube-powered **YouTube Music** experience inside the YouTube **Music** category with **Quick Picks**, **Liked Music** from your signed-in account, mood & genre filter chips, artist/album/playlist collection views, categorized Music Search, and continuous paginated loading.

### ⚡ Faster Stream Loading & Smooth Animations
- **Faster Ad-Free Stream Resolution:** Eliminated duplicate `/next` metadata requests, pre-warmed `visitorData` (and reused it across InnerTube responses), and decoupled **SponsorBlock**, descriptions, related videos, and caption fallbacks so **Play** and quality chips appear much sooner.
- **Smooth Track & Sheet Transitions:** Added smooth Next/Previous track transitions across the Audio Player, Video Player (both portrait and landscape title pills), and `MiniPlayer` (artwork crossfades + sliding titles), plus crisp transitions across the **YouTube** tab, **YouTube Music** hub navigation, `YouTubeWatchSheet`, and floating `MiniPlayer` badges.

### 🔄 Playback, Navigation & Reliability
- **YouTube Playlist & Audio Handoff Fixes:** Fixed playlist music playback transitions into the `MiniPlayer` and `InAppMusicPlayer` sheet, plus Home Audio & Recently Played card audio-mode playback.
- **Smart Reopen to YouTube Tab:** When closing and reopening the app while background YouTube video or music playback is active, Horizon Player now opens directly to the **YouTube** tab (and **Music** category for audio tracks) instead of resetting to Home.
- **Auto-Reveal Top Bar When Scrolling Stops:** Updated the auto-hiding YouTube top bar so that after scrolling down hides it, it automatically slides back into view ~0.5 seconds after scrolling and flinging stop (while still revealing immediately when swiping down).

## 1.3.3

### 📺 YouTube Navigation & Controls
- **YouTube Back Button & Exit Toggle:** Added a **YouTube back button & Back to close app** switch inside **YouTube Options** (`ON` by default). When enabled, entering the YouTube tab hides the bottom navigation bar, shows the top-left `←` button to return Home, and closes the app when pressing system Back from the YouTube root; turning it `OFF` restores the bottom navigation bar and standard tab Back behavior.

## 1.3.2

### 📺 YouTube Layout & Browsing Improvements
- **2-Column Phone Grid Fix:** Fixed YouTube **Grid** view on phones by using a 2-column grid (`GridCells.Fixed(2)`) below `600dp` width while preserving adaptive multi-column grids (`245.dp`) on tablets.
- **Auto-Hiding Top Bar & Hidden Bottom Navigation:** Hid the bottom navigation bar while inside the YouTube tab (with `← YouTube` back navigation + system Back return to Home) and added a smooth scroll-collapsible top bar that hides when scrolling down and reveals when swiping down.
- **Cleaner Header Space:** Removed `• Ad-Free` header text and country/SponsorBlock status pills (`IN` / `SB ON`) from the feed header while keeping channel-specific **`Video` / `Playlist`** filter pills.

## 1.3.1

### 🎛️ Player Controls Fix
- **Top-Right Audio Mode & Video Quality Controls:** Moved the **Audio Mode** (`MusicVideo`) and **Video Quality** (`HD`) quick actions out of the bottom-right control group and set them as defaults in `top_right_controls` (`AppearancePreferences` + `PlayerControls`), keeping bottom-right playback controls uncluttered.

## 1.3.0

### 📺 Native Ad-Free YouTube Experience
- **Dedicated YouTube Tab:** Added a complete ad-free YouTube browser tab with swipeable categories (**Subscriptions**, **Music**, **Playlist**, **Saved**, **History**, **Download**), default **Grid** layout (switchable across **Grid**, **List**, and **Card**), country selector, Shorts filter (`OFF` by default), and pull-to-refresh.
- **Channel-Specific Subscriptions & Playlists:** Added an avatar strip for subscribed channels (with automatic account subscription sync, OPML/JSON import-export, and paginated channel uploads) plus a channel-specific **Video / Playlist** switcher to browse and play a channel's public playlists directly.
- **Playlists, Music, Watch Details & Downloads:** Added paginated YouTube **Music** discovery, custom and synced account **Playlists**, Watch Details sheet with expandable descriptions, chapters, comments, manual quality selection up to **4K (2160p)** via bounded loopback HTTP proxying (`6 MiB` chunks), YouTube VTT subtitles, live HLS variants, BotGuard/WebView verification support, **SponsorBlock** auto-skip, and public folder downloads (`Download/HorizonPlayer/YouTube`).

### 🔄 Seamless Video ↔ Audio Switching & Playback Reliability
- **Instant Mode Switching:** Added seamless **Video ↔ Audio** mode switching directly inside the video player, `InAppMusicPlayer`, and floating `MiniPlayer` (using distinct **MusicCast** and **MusicVideo** icons).
- **Reliable Handoff & Resume Sync:** Fixed `MediaPlaybackService` handoff teardown when expanding from MiniPlayer back into video, added keyframe resync on `Surface` reattachment and Home/Recents return so inter-frame VP9/H.264 playback never freezes on a black screen, preserved external adaptive audio across forward/backward seeks, and prevented `MainActivity` / `MediaPlaybackBinder` leaks.

### ⚡ Tablet Smoothness, Navigation & Memory Optimizations
- **High-Refresh & Big-Screen UI:** Enabled highest matching display refresh-rate selection (`MainActivity`), tuned tablet grid columns (`245.dp`), lighter tablet frosted blur radius (`16.dp`), single adjacent tab preloading, expanded remote image memory cache (`48 MiB`), and extended top bar frosted blur across sub-category strips.
- **Main-Thread IO Fixes:** Removed synchronous disk/ContentResolver lookups from `ThumbnailRepository.peekThumbnailFromMemory()` and moved stale shader cleanup in `PlayerViewModel` to background I/O.
- **Streamlined Navigation Tabs:** Merged **Movies / Videos** alongside **YouTube** customization and drag-to-reorder in Bottom Navigation preferences.

## 1.2.1

### ⚙️ Settings & Android 17 Frosted Depth
- **Unified Sub-Screen Frosted Depth UI:** Applied **Android 17 Frosted Depth** styling—translucent bordered cards, unified top bars, and clean section headers—across all preference sub-screens (Appearance, Audio, Player, Decoder, Folders, Advanced, Updates, and more), regardless of the root Settings screen style.
- **Smoother Defaults & Layout Cleanup:** Defaulted Settings screen style to **Android 17 Frosted Depth**, aligned grouped `SwitchPreference` highlight colors, updated the **Logging** (**Verbose logging** & **Dump logs**) section to use the frosted `PreferenceCard`, and moved **Navigation bar style** selection directly into top-level Preferences without duplicating it at the bottom of Appearance.

### 🎵 Music & Library Polish
- **Selectable Currently-Playing Indicator:** Added a **Currently playing indicator** preference in Audio Settings (**Frosted Pill**, **Spinning Vinyl**, **Equalizer Chip**) applied across Music tab cards and Home sound cards.
- **Music Grid Card Alignment:** Added inner metadata padding on Music song and album grid cards so playing track titles, artists, and durations never crowd the highlighted card border.
- **Movies & Series Improvements:** Always merged series posters with an episode list sheet on tap and eliminated the probe delay when opening Movie Details.

### 🧭 Navigation Bars & MiniPlayer Fixes
- **Matching Translucent Top & Bottom Bars:** Enabled real backdrop blur on `BrowserTopBar` across tabs, matched the full-docked bottom navigation bar's blur and frosted translucency directly to the top bar, and preserved top bar content padding in embedded folder lists.
- **Full-Height Pushed Screens with MiniPlayer:** Removed the outer host black bottom inset strip behind the compact floating circular MiniPlayer so scrollable pushed screens such as Movie Details render edge-to-edge cleanly.
- **Smooth Audio Player Sheet Transition:** Replaced the corner-clipped MiniPlayer-to-Audio-Player morph with a clean full-width bottom sheet slide and rounded top corners, eliminating the empty rectangular container artifact and horizontal content cropping when expanding or collapsing on phones and tablets.

## 1.2.0

### 🧭 Navigation Bar, Top Bar & Appearance
- **Navigation Bar Styles & Tabs:** Added dedicated bottom tabs for **Home**, **Movies**, **Videos**, **Music**, **Stream**, and **Profile** with drag-to-reorder and per-tab toggles in Appearance Settings, plus moved search to the top bar.
- **Full & Floating Nav Styles + Tab Glow:** Added a **Navigation Bar Style** chooser (**Floating Liquid Glass**, **Floating Tab Glow**, **Full Navigation Bar**, **Full Navigation Bar (Clean)**, **Simple**) and a **Settings Style** chooser.
- **Rounded Frosted Top & Bottom Bars:** Styled both `BrowserTopBar` and the full docked navigation bar with matching translucent frosted surfaces, `24.dp` rounded corners, curved hairline dividers, and accent glow.

### 🎬 Movies, Series & Library
- **Redesigned Movie Details & Episode Cards:** Rebuilt `MovieDetailsScreen` with parallel metadata/progress loading, **Cinemeta** fallback, improved title matching (`WyzieMediaMatcher`), and episode cards with TMDB thumbnails, titles, descriptions, per-episode resume tracking, and a green watched badge when all episodes are completed.
- **Swipeable Video Sub-Tabs:** Made **Folders** and **All Videos** sub-tabs swipeable inside Videos.

### 🎵 MiniPlayer, Audio & Fixes
- **Spinning Circular Disc MiniPlayer:** Redesigned `MiniPlayer` into a right-aligned spinning disc with swipe-to-dismiss and direct single-tap player launch from the **Audio Pulsing** card.
- **Smooth Audio Transitions & Stability:** Fixed blur flicker and ghosted sheet overlap when opening/closing the in-app audio player, fixed a Liquid Glass `RectangleShape` crash, removed the home gesture hint overlay, and eliminated floating nav bar jitter.

## 1.1.0

### ✨ Animations & Smoothness
- **Smooth Entrances & Transitions:** Added a 260ms fade-in when entering `MovieDetailsScreen`, a 250ms root fade-in in `PlayerActivity` to prevent first-frame blink, and a non-bouncy spring entrance for `MiniPlayer`.
- **List, Card & Dialog Motion:** Added spring fade-in/fade-out to `mediaItemMotion()` for list items, unified `MusicLibraryContent` card press feedback with `AppMotion.Spatial` springs, and added upward lift to `appDialogEnter` plus a new `appScreenEnter` helper.

### 🐛 Fixes & Polish
- **MiniPlayer on Streaming Tab:** Fixed `MiniPlayer` staying hidden when switching from the All Media tab to the Streaming tab (`isHomeTabActive` tracking in `NavigationBarState`).
- **Hero Card & Settings:** Removed the top status pill and `CONTINUE WATCHING` text from the Continue Watching hero card; matched Logging section horizontal padding and connected card shape to Data & Cache.

### ⚡ Performance & Releases
- **Runtime & Build Optimizations:** Expanded `baseline-prof.txt` hot paths, stripped `Log.i`/`Log.w` in release builds, disabled Jetifier, and enabled PNG crunching.
- **Multi-ABI Release APKs:** Updated release workflow to build all 5 ABI splits (`universal`, `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).

## 1.0.9

### 🎧 Bit-Perfect USB DAC & AutoEQ
- **Bit-Perfect USB DAC Output:** Added native C++ exclusive AAudio/MMAP output (`horizonplayer_audio` with Oboe) to bypass Android AudioFlinger resampling for local lossless playback, with automatic USB DAC detection (`UsbDacMonitor`).
- **Audio & DAC Info + Signal Path:** Added Output Device, Bit-Perfect Mode, and Signal Path details to the Audio information sheet (`AudioPropertiesSheet`) and codec badge tap dialog.
- **AutoEQ (15-Band Parametric EQ):** Added native 15-band `ParametricEq` C++ engine, target curve selector, and searchable online headphone/IEM model picker in Audio Settings.

### 🎨 UI, Search & Performance
- **Movies & Details:** Replaced movie/episode progress seekbars with a top-right green watched checkmark; fixed landscape poster scaling in `MovieDetailsScreen`; removed duplicate duration pill in `CinematicHorizonHub`.
- **Settings & MiniPlayer:** Constrained `MiniPlayer` width (`460.dp`) in landscape mode, added bottom `contentPadding` across all preference screens, wrapped `Dump logs` in a card, and added `Bit-Perfect`, `AutoEQ`, `Dump logs`, `Updates`, and `Wallpaper` to Settings Search.
- **Animation Performance:** Deferred `pulseScale` reads to `Modifier.graphicsLayer` to eliminate 60/120fps recomposition jitter.
- **Defaults:** Defaulted Battery Saver and Hide Navigation Bar Labels to `OFF`.

## 1.0.8

### 🎨 UI, Audio Player & Format Badges
- **3-Column Tablet Landscape Audio Player:**
  - Updated tablet landscape layout to `1/3` Audio Player, `1/3` Lyrics, and `1/3` Playlist side-by-side.
- **Squircle Liquid Glass UI:**
  - Updated video player and Liquid Glass buttons to a unified squircle/rounded-square (`RoundedCornerShape(22)` / `14.dp`) design.
- **SVG Format Badges & Episode Progress:**
  - Added format badges to portrait and landscape video player top controls, full `MediaInfoOps` badge probing on Continue Watching, larger `24dp` badges on Movie Details, and a bold **MP4** SVG badge.
  - Synced episode progress bars and watched checkmarks with `PlaybackStateRepository` in **Movie Details**.
- **Onboarding & IzzyOnDroid Readiness:**
  - Aligned onboarding permission cards to equal height, updated launcher icons to **Aura Aperture**, and added Fastlane metadata & screenshots.

## 1.0.7

### 🎨 UI, Format Badges & Polish
- **Audio Player Redesign & SVG Quality Badges:**
  - Added SVG audio quality & format badges (`HI-RES`, `FLAC`/`ALAC`/`LOSSLESS`, `DOLBY`/`DD+`/`DTS`, and standard formats) to the audio player header bar.
  - Redesigned transport controls with a wider play/pause pill, tighter previous/next buttons, centered speed chip, glass headset/codec pills, dynamic sleep timer countdown chip, and separate video/audio seekbar style.
  - Improved tablet landscape layout with bottom-right collapse button placement above the lyrics timer.
- **SVG Media Format Badges:**
  - Added crisp SVG format badges (resolution, video codec, audio codec, subtitles, and a bold **MP4** badge) to **Continue Watching**, **Movie Details** (larger `24dp` icons), and both **Landscape** and **Portrait** **Video Player** controls.
  - Added a **Show format badges** on/off toggle in **Preferences → Player Layout** and removed the redundant runtime text above the Continue Watching title.
- **Squircle Player Controls & Preferences Icons:**
  - Updated video player control buttons from circular to a modern squircle (`RoundedCornerShape(30)`) design.
  - Increased icon sizes in **Preferences** (`28dp` on bento cards, `26dp` on list rows).
- **Preferences & Wallpaper Redesign:**
  - Updated Preferences icons to a unified frosted glass style, aligned Quick Access tiles, and removed duplicate entries and profile badges.
  - Aligned the **Logging** section (`Verbose logging` & `Dump logs`) in **Advanced** preferences to match the full-width card layout.
  - Polished the **Wallpaper** preset cards with portrait proportions, gradient label scrims, and pill value badges.
- **Spotlight Gestures Guide:**
  - Improved portrait dialog layout and simplified the guide to show once on initial launch.

### 🎬 Movies & Library Improvements
- **Watch Progress Bar & Series Polish:**
  - Added a watch progress bar to **Movies** tab poster cards and under the **Play Movie / Resume** button in **Movie Details**.
  - Updated merged series poster badges to show `S01` instead of `S01E01` and trimmed **Continue Watching** titles cleanly after `SxxExx`.
- **Movies Tab Navigation:**
  - Preserved the active **Movies** tab when navigating back from **Movie Details** and fixed tab snapping between **All Media**, **Movies**, **Videos**, and **Music**.
- **Pull-to-Refresh, Lecture Filtering & Direct Play:**
  - Enabled pull-to-refresh in the **Movies** tab and wired **Open movie details on tap** so turning it off starts playback directly.
  - Improved `MovieClassifier` to exclude underscore-separated lecture, class, and study videos from the **Movies** tab.
- **Sort & View Options Cleanup:**
  - Streamlined Sort & View options for **All Media**, **Movies**, and **Music** tabs.
- **Logging & Diagnostics:**
  - Added **Verbose logging** and **Dump logs** options in **Advanced** settings.
  - Updated MediaInfoLib report attribution to **HorizonPlayer**.
- **Smaller APK Download:**
  - Enabled native library compression (`useLegacyPackaging = true`) to significantly reduce APK download size.

## 1.0.6

### 📱 Portrait Picture-in-Picture & Player Orientation Fixes
- **True Portrait PiP Support:**
  - Resolved an issue where vertical / portrait videos would switch to a landscape PiP window.
  - Video aspect ratio is now respected when entering PiP mode (`videoAspect <= 1.0` maintains portrait sensor orientation).
  - PiP window aspect ratios are now properly clamped within Android's valid system PiP range (`0.41841..2.39`), allowing tall portrait videos (such as 9:16, 9:19.5, or 9:21) to enter PiP smoothly without squishing or orientation distortion.

### 🎬 Dedicated Movies Hub & Rich Media Metadata
- **High-Definition Movie Posters & Thumbnails:**
  - Upgraded TMDb online poster queries from `w500` to high-resolution `w780` and backdrops to `w1280`.
  - Expanded `RemoteImage` decoding threshold up to 2048px so posters remain razor-sharp when scaling cards with the Poster Size slider without pixelation or blur.
  - Added high-resolution local video thumbnail fallback (`360dp` high-DPI bounds via `ThumbnailRepository`) for movies without online artwork, replacing placeholder icons with crystal-clear frame previews.
- **Smart Movie & Series Detection:**
  - Added dedicated Movies view and smart `MovieClassifier` that automatically categorizes feature films, series, and anime while hiding recognized items from generic video folders.
  - Excluded lecture/study keywords and added support for user-configurable `movieExcludedFolders`.
- **Rich Movie Details Screen:**
  - Movie Details sheet featuring poster artwork, synopsis, cast/crew info, runtime, audio/subtitle tracks, and direct play actions.
  - Added adjustable Poster Size slider and flexible List / Grid view options.
  - Filter-specific empty state guidance for *Unwatched* and *Started* movies.

### 📊 MediaInfo & Format Badges
- **Comprehensive Media Format Badges:**
  - Integrated `mediainfo-lib` and media format SVG badges for HorizonPlayer.
  - MediaInfo bottom sheet displaying detailed container, video, audio codec, and subtitle format badges.
  - Added color-coded badges to Player title pill and media cards.

### 🎨 UI & Preferences Modernization
- **Aurora Bento Hub for Settings & Onboarding:**
  - Redesigned Preferences and Permission / Onboarding pages with the modern Aurora Bento Hub layout.
  - Applied Unified Frosted Glass icon styling across settings categories and quick-access tiles.
  - Cleaned up redundant appearance, decoder, and folder settings entries.
- **Spotlight Gestures Guide & HUD Polish:**
  - Gestures guide popup now shows once on first launch with optimized portrait width and scrolling.
  - Simplified labels to *Video* and *Music*.
  - Continued Watching cards now feature premier cinema titles with smart media badges and depth shadows.
- **Advanced Logging & Diagnostics:**
  - Added a dedicated Logging section (Verbose logging, Dump logs, and built-in debug log viewer) in Advanced Settings.

### ⚡ Performance & Core Upgrades
- **mpvlib Core Update:**
  - Updated `mpvlib` to `1.1.8.9` for improved stability and decoding performance.
  - Fixed erratic video seeking and backward-seeking drift by configuring `demuxer-lavf-linearize-timestamps` to `auto`.
- **APK Compression & Size Optimization:**
  - Enabled native library compression in APK packaging to significantly reduce download size.

## 1.0.5

### 🔤 Montserrat Default Typography
- **Built-In Geometric Montserrat Font:**
  - Bundled the official `montserrat.ttf` variable font (full 100–900 weight range) directly within the app for 100% offline out-of-the-box typography.
  - Set **Montserrat** as the default font family across all Material 3 Expressive headings, titles, labels, and body text.
  - Updated **Settings > Appearance > App font** and the Google Fonts sheet with Montserrat as the recognized built-in default font.

### 🚀 Redesigned Update Screen & Experience
- **Interactive Hero Radar Status Card:**
  - Complete visual overhaul of the update page with dynamic dual-orbital radar scanning animations during release checks.
  - Glowing status badges for *Up to Date*, *Checking*, *Update Available*, and *Ready to Install*.
  - Live animated download progress bar with percentage indicator, transfer status, SHA-256 verification, and cancel controls.
- **Embedded Release Notes & Changelog Bento Card:**
  - Displays formatted Markdown changelog, architecture badges (`arm64-v8a`), and download size directly on the update screen.
- **Permanent Stable Channel Locking:**
  - Update channel is permanently set to **Stable** to ensure all users receive verified official milestone releases directly from GitHub.
  - Background workers and startup checks exclusively target the Stable release endpoint.

### 🛡️ OTA Resiliency & Compatibility
- **Backward-Compatible Asset Publishing:**
  - CI release workflows now publish both `HorizonPlayer-*` and legacy `HorizonPlayer-*` APK assets to guarantee seamless OTA discovery for older client builds (v1.0.3 and earlier).

## 1.0.4

### 🚀 Horizon Player Rebranding & Evolution
- **Official Identity Rebranding to Horizon Player:**
  - Standardized the app name to **Horizon Player** across the entire UI, package strings, build outputs, and documentation.
  - Linked GitHub OTA updates, release workflow asset generation, and in-app update checks directly to `Krishna1998/Horizon-Player`.

### 🎛️ Next-Gen Volume & Brightness HUD Styles
- **6 Hand-Crafted Selectable HUD Styles:**
  - Added full visual HUD customization under **Settings > Appearance > Volume & Brightness HUD Style**:
    - **Dynamic Island**: Sleek top-docked liquid capsule with smooth spring physics and real-time numeric readouts.
    - **Hyper-Notch Matrix**: Dual-body floating architecture featuring a standalone satellite radar orb and frosted glass pill slider.
    - **Aero Dual-Tone**: Apple VisionOS-inspired dual-chamber glass card with an isolated tactile icon chamber and illuminated slider.
    - **Segmented Blocks**: Cyberpunk-inspired discrete vertical 10-block glass ladder with progressive glow and overboost indicators.
    - **Soundstage**: Expansive horizontal bento card with separate circular icon badge, tabular digit readouts, and overboost banner.
    - **Classic Capsule**: Iconic vertical rounded pill filled with the active theme gradient.
- **Enlarged High-Visibility Dimensions:**
  - Significantly expanded horizontal sliders (up to `336.dp` width, `78.dp` height, and `9–10.dp` thick progress tracks) for effortless glanceability and one-handed thumb reach.
  - Extended vertical slider length to `220.dp` and increased width to `42.dp` for wider swipe travel and finer volume/brightness precision.

### 🌊 Visualizer & Aesthetic Refinements
- **Pure Floating Audio Pulsing Waveform:**
  - Removed the slim horizontal baseline line from the Cinematic Horizon audio visualizer for an organic, floating waveform aesthetic.

## 1.0.3

### 📱 Picture-in-Picture Lock Automation & Persistence
- **Automated Pause PiP on Screen Lock:**
  - Added dedicated screen-off broadcast receiver in `MediaPlaybackService` and enhanced `PlayerActivity` PiP lifecycle tracking.
  - Automatically pauses video/audio playback when the phone is locked or screen turns off while in Picture-in-Picture mode, keeping playback state and notification controls intact so playback can be manually resumed whenever desired.
- **PiP Aspect Ratio & Geometry Stability:**
  - Guaranteed persistent stretch and crop aspect ratios across lock/unlock cycles in PiP mode without pillarboxing squishing.

### ⏱️ Sleep Timer Perfection & Streamlined Settings
- **In-Sheet Fade-Out Duration Slider (3s to 30s):**
  - Integrated the gentle audio fade-out slider (configurable from 3s to 30s) directly into the Sleep Timer dialog (`MoreSheet.kt`).
  - Removed duplicate fade-out slider from Audio Preferences to consolidate all sleep timer controls in one intuitive location.
- **Perfect End-of-Track Synchronization:**
  - Synchronized track completion so the sleep timer stops playback cleanly 1 second before track end without premature cut-offs or 1–2 second bleed into the next track.
- **Granular `HH:MM:SS` Time Input:**
  - Upgraded custom duration input with dedicated Hours, Minutes, and Seconds fields for precise countdown configuration.

### 🌅 Cinematic Horizon Streamlined Experience
- **Dedicated Cinematic Horizon Home:**
  - Completely unified the home experience around **Cinematic Horizon**, removing legacy Dual Horizon layout options and simplifying Home preferences.
  - Added **Show Continue Watching** toggle in **Settings > Appearance > Home & Media Library**.

### 📦 Build & Release
- **Standardized Release Artifacts:**
  - Updated release workflow artifact naming to `V&MPlayer-arm64-v8a-<version>.apk` with full backward and forward compatibility in the in-app OTA update manager.

### 🎨 About Screen
- **Author Badge Polish:**
  - Highlighted "By Krishna" badge with enlarged bold styling (`titleMedium`) and refined heart icon styling.

## 1.0.2

### 📱 Picture-in-Picture & Stretch Mode Fixes
- **Persistent Stretch Aspect Ratio in PiP:**
  - Resolved an issue where selecting Stretch aspect ratio and entering Picture-in-Picture (PiP) mode would shrink or squish the video into a narrow portrait pillarbox frame upon locking and unlocking the device.
  - PiP now preserves the correct landscape stretch geometry across lockscreen and orientation changes.
  - Kept PiP actions, receivers, and playback transitions active across lock/unlock cycles.
- **Automated Pause PiP on Screen Lock:**
  - Added **Pause PiP on screen lock** setting under **Settings > Player Preferences**.
  - Automatically pauses playback when locking the phone in Picture-in-Picture mode while preserving the paused frame and controls, allowing users to manually resume playback via the lockscreen notification or PiP play button.

### 🌅 Cinematic Horizon & Dual Horizon Evolution
- **Cinematic Horizon Default Home Layout:**
  - Introduced **Cinematic Horizon** as the flagship home layout with customizable Hero Spotlight cards and smooth media rails.
  - Renamed BentoFusion cleanly across settings, themes, and views to **Dual Horizon**.
  - Added full section reordering and independent card/rail scale controls (Hero spotlight, Video rail, and Audio Pulsing).
  - Added **Show Continue Watching** toggle and **Home Screen layout** selector under **Settings > Appearance > Home & Media Library**.

### ⏱️ Intelligent Sleep Timer & Audio Fade-Out
- **Configurable Fade-Out Slider (3s to 30s):**
  - Added a gentle audio fade-out duration slider (configurable from 3s to 30s, default 10s) directly inside the Sleep Timer dialog (`MoreSheet.kt`) and in **Audio Preferences**.
  - Gradually attenuates playback volume down over the selected seconds before the timer expires or track ends.
- **Precise End-of-Track Synchronization:**
  - Guaranteed exact track ending without spillover or bleeding into the next track (stops cleanly 1.0s before EOF or on EOF boundary).
- **Hours : Minutes : Seconds (`HH:MM:SS`) Custom Input:**
  - Upgraded the sleep timer custom time input with dedicated Hours, Minutes, and Seconds fields for granular countdown precision.

### 🧭 Navigation & Fluid Experience
- **Liquid Bubble Glass Floating Navigation Bar:**
  - Upgraded floating bottom navigation pill with frosted specular reflections, convex rim lighting, and theme-synced colorful icons.
  - Fully removed the obsolete legacy navigation bar in favor of modern edge-to-edge floating navigation.
  - Enforced permanent visibility for essential tabs (Home & Streaming) with customizable optional tabs.
  - Pre-warmed `NetworkStreamingViewModel` at launch to eliminate lag when switching to the Streaming tab.

### 🌌 Visualizer & Customization Upgrades
- **Galaxy Singularity (Dual Event Horizon) Wavy Visualizer:**
  - Revamped audio visualizer with Galaxy Singularity dual ribbon event horizon aesthetics and smooth vsync animations.
- **Custom App Wallpaper System:**
  - Added background wallpaper engine with customizable preset gradients, custom image picker, and ambient blur fallbacks.
- **Samsung One UI Style Floating Bottom Search Pill:**
  - Moved settings search to an ergonomic, one-handed bottom floating pill that neatly docks above the audio mini-player.

### ℹ️ Futuristic Quantum Spatial About Screen & OTA Updates
- **Futuristic About Hub:**
  - Completely redesigned About Screen featuring interactive cosmic nebula canvas with spatial gyroscope tilt interactions.
  - Integrated in-app OTA update checker directly connected with GitHub releases.
- **Enhanced Secure Folder Protection:**
  - Added prominent data loss safety warnings and one-tap restore functionality for Xiaomi/HyperOS dual space uninstallation safety.

## 1.0.1

### 🔊 Audio Player Vertical Volume Gestures & Floating HUD Pill
- **Vertical Volume Swipe on Album Cover:**
  - Implemented vertical touch gesture control directly on the Audio Player cover art with seamless horizontal swipe track-switching coexistence.
  - Smoothly drives master volume (0–100%) and seamlessly engages MPV volume boost (up to the configured boost cap) when volume reaches 100%.
  - Added tactile haptic ticks via `volumeHaptics` and real-time floating `VolumeSlider` liquid glass HUD pill with auto-hide timer.
  - Added user toggle `Audio Volume Gesture` in both **Audio Preferences** and **Gesture Preferences**.

### 🎨 Fusion Rail Header Styles & Customization
- **5 Attractive Rail Header Aesthetics:**
  - Added `Fusion rail header style` setting under **Settings > Appearance > Fusion & Media Library**:
    - **Liquid Glass Capsule (Default)**: Floating frosted capsule with glowing circular glyph and luminous pill counter.
    - **Cyber Glow Pillar**: Laser accent bar with uppercase subtitle track label and high-contrast badge.
    - **Frosted Bento Strip**: Enclosed glass card bar with count subtitle and shortcut action chip.
    - **Fluid Pulse Dot**: Minimalist living pulse dot indicator with soft pill counter.
    - **Studio Luxury Aperture**: Micro-eyebrow category title with bold editorial headline and item bracket.
  - Dynamically updates section titles for Movies/Videos and Music across the Fusion hub.

### 🔄 Interface Restart Prompt for Smooth Experience
- **Restart Recommended Dialog:**
  - Automatically prompts an intuitive restart dialog whenever changing key visual appearance settings (App Theme, Custom Themes, Fusion Rail Header Style, Audio Pulsing Progress Style) to keep app performance and UI rendering silky smooth across all activities.

### ⚙️ Clean Default Preferences Alignment
- **Optimized Defaults for Modern Media Playback:**
  - Set default `showRepeatShuffleOverlay` = **Off**.
  - Set default `showActionFeedbackOverlay` = **Off**.
  - Set default `showResumeIndicatorOverlay` = **Off**.
  - Set default `pinchToZoomSubtitles` = **Off**.
  - Set default `swipeSubtitlesToSeekDialog` = **Off**.
  - Set default `batterySaver` = **On**.
  - Set default `thumbnailGenerator` = **Auto** (tries MediaStore first with Native fallback for maximum coverage).

### 🚀 Performance & Visual Enhancements
- **Ultra-Smooth Audio Pulsing Seekbar:**
  - Eliminated 1-second step ticking on the Audio Pulsing hero card seekbar with continuous vsync frame-clock animation.
- **Branding Assets Clean-up:**
  - Streamlined branding SVG assets and updated primary identity icon to the Velvet Nebula Aura Aperture design.

## 1.0.0

### 🔮 Fusion Experience, Music Sub-Categories & Performance Architecture
- **Unified "Fusion" Branding & Clean Interface:**
  - Transitioned all user-facing BentoFusion terminology cleanly to **Fusion** throughout the app (browser headers, sub-tabs, settings, and cards).
  - Streamlined horizontal media rail naming: updated `Video/Movie` to **Movies / Videos**.
  - Completely removed the redundant standalone Music tab from the bottom navigation bar and navigation bar preferences in favor of the rich, unified Fusion hub.
  - Removed duplicate Clear Thumbnail Cache option in Appearance Settings in favor of Advanced Settings.
  - Dedicated Liquid Glass preference to the main Settings page, eliminating duplicate navigation entries in Appearance Settings.
- **Fusion Music Sub-Category System & Custom Ordering:**
  - Expanded Fusion Music with full sub-category filtering and browsing: **All Music**, **Favorites**, **Playlists**, **Folders**, **Albums**, and **Artists**.
  - Added dedicated interactive bottom sheets (`AlbumDetailSheet` and `ArtistDetailSheet`) with full tracklists, album art, and direct track playback.
  - Added full drag-and-drop reordering and on/off toggles for Music Sub-Tabs in **Audio Settings**.
  - Dynamic default selection: whichever sub-category is placed 1st in the reorder list is automatically selected as the default view upon entering the Music tab.
- **Glass UI Watch Analytics Separation:**
  - Separated Profile Watch Analytics into dedicated, elevated glass cards: **Most Watched** for video media and **Most Listened** for audio tracks, each with specialized iconography, custom containers, and stats.
- **Hardware-Accelerated Panel Performance:**
  - Optimized real-time panel transitions (`PlayerPanels` and `DraggablePanel`) using hardware-accelerated render layers (`graphicsLayer`) to eliminate animation jitter and dropped frames when opening panels with Liquid Glass enabled.
- **Curated Theme Presets Renaming:**
  - Refined flagship themes: `Deep Midnight Cyan` &rarr; **Deep Midnight**, `Nordic Glacial Mint` &rarr; **Nordic Glacial**, and `Velvet Nebula Violet` &rarr; **Velvet Nebula**.

### 🎵 Live Audio Pulsing Sync, All Media Mini-Player Coordination, Duration Cut-Out Slider & Videos Folder View
- **Real-Time Audio Pulsing Live Sync:**
  - Resolved track sync delay when changing music in the audio player (next, previous, or auto-advancing queue).
  - Implemented multi-criteria session matching (`originalUri`, `playableUri`, `stableId`, `title`, and local path variants) with dynamic synthesis of active session items so Audio Pulsing instantly reflects the currently playing song title, artist, codec, live duration, and real-time remaining time without requiring a manual refresh.
  - Linked interactive Previous, Play/Pause, and Next buttons on the Audio Pulsing hero card to live `PlaybackSession` queue commands with seamless fallback to alphabetical library traversal.
- **Contextual Music Mini-Player Suppression on All Media:**
  - Integrated `NavigationBarState.isAllMediaTabActive` coordination via `DisposableEffect` on `MediaLibraryContent`: the bottom floating music mini-player bar automatically and smoothly hides whenever the user is browsing the **All Media** tab, preventing UI overlap and redundancy with the Audio Pulsing hero card.
- **Video Duration Cut-Out Timing Slider (0 to 2 Hours, 15-Minute Intervals):**
  - Added new configurable setting `minimumVideoHorizonDurationMinutes` (range: 0 to 120 minutes with 15-minute discrete steps: 0m, 15m, 30m, 45m, 60m, 75m, 90m, 105m, 120m).
  - Integrated a dedicated Material 3 Slider card in **Settings > Media library** (Folders & files) and indexed it under Settings Search for instant discovery.
  - Applied the duration cut-out threshold across both the **All Media Video/Movie rail** and the **Recently Played rail**, automatically filtering out short video clips while fully preserving audio tracks and songs.
- **Folder View in Videos Tab (Media Library):**
  - Added folder browsing support to the **Videos** tab in Media Library via interactive filter chips (`[ Folders ]` and `[ All Videos ]`), defaulted to Folders.
  - Tapping a video folder seamlessly navigates into the folder and displays all contained video files with thumbnail previews and playback info, matching the music tab's intuitive folder browsing experience.

### ☀️ Light Mode Audio Player Contrast & Readability
- **Dynamic Luminance-Aware Atmospheric Scrim:**
  - Resolved unreadable text and icons in Light Mode by dynamically adapting the full-screen atmospheric canvas overlay over blurred cover art based on theme luminance (`surface.luminance() < 0.5f`).
  - In Light Mode, replaced the hardcoded dark black scrim (`Color.Black` 0.42f–0.85f) with a luminous frosted light surface gradient (`surface` 0.55f–0.94f) ensuring dark charcoal typography (`#1C1B1F` and `#49454F`) has 100% crystal-clear contrast and WCAG AAA compliance.
- **Adaptive Ambient Color Mesh & Watercolor Glow:**
  - In Light Mode, ambient color extraction now selects light vibrant and light muted palette tones with softened translucency (0.25f / 0.15f), providing an airy watercolor glow over the light surface without darkening or muddying the canvas.
- **Theme-Aware Glass UI Pills & Drop Shadows:**
  - Glass capsules (`audioGlassSurface`) in Light Mode now utilize elevated surface containers with enhanced contrast specular outlines (`outlineVariant`), giving transport buttons, track pills, and speed controls clean floating tactile depth.
  - Adapted album art card shadows and borders for Light Mode, replacing aggressive 60% black drop shadows with natural, soft 22% ambient shadows and luminous white top specular rims.
- **Seekbar Track Legibility in Light Mode:**
  - Liquid seekbar and standard seekbar base tracks now automatically evaluate surface luminance, ensuring unplayed tracks retain subtle, distinct contrast in Light Mode rather than blending invisibly into white backgrounds.

### 🌌 Dual-Horizon Rails & Smart Audio Architecture
- **Glass UI Section Titles & Streamlined Rail Naming:**
  - Added frosted Glass UI capsule styling to all section titles (**Music**, **Video/Movie**, **Recently Played**, **AUDIO PULSING**) featuring translucent backdrops, glowing specular rims, and embedded count badges.
  - Simplified and streamlined rail titles: renamed `Sonic Soundstage Horizon` to **Music**, and `Cinematic Video Horizon` to **Video/Movie**.
- **Exclusive All Media Horizon Layout:**
  - Removed vertical redundant list of media under **Media Library > All Media** so the tab exclusively showcases the Bento Horizon Hub (Sonic Soundstage Horizon, Audio Pulsing, Cinematic Video Horizon, Recently Played).
- **Audio Pulsing Dedicated Controls & Clean Thumbnail:**
  - Integrated interactive Previous, Play/Pause, and Next transport controls directly into the Audio Pulsing hero card with live playback state sync and seamless playlist traversal.
  - Removed the play button overlay and codec badge overlay from the thumbnail in Audio Pulsing for an uncluttered cover art presentation.
- **Dynamic Time Format (`-MM:SS/MM:SS`):**
  - Updated live remaining time display in Audio Pulsing and Horizon cards from `-MM:SS remaining` to `-MM:SS/MM:SS` (remaining time / total duration).
- **Title-Wise Audio Sorting in Media Library:**
  - Audio files under **Media Library > All Media** and **Music** tabs are now sorted title-wise (by track title in natural alphabetical order), ensuring clean alphabetical track discovery.
- **Original Audio Codec & Real-Time Remaining Time:**
  - Audio Pulsing hero card detects and displays the file's original audio codec alongside live remaining and total duration (`-MM:SS/MM:SS`).
- **One UI 9 Continuous Fluid Waveform Visualizer:**
  - Upgraded Audio Pulsing visualizer to Samsung One UI 9 3-tier aurora wave visualizer with continuous vsync frame-clock accumulation eliminating loop stuttering.
- **Sonic Soundstage Horizon & Cinematic Video Horizon Position Sweep:**
  - Swept positions: Sonic Soundstage Horizon placed at the top of the screen (Rail 1), Audio Pulsing in the center (Hero 2), Cinematic Video Horizon below Audio Pulsing (Rail 3), and Recently Played at the bottom (Rail 4).
- **Sonic Soundstage Horizon (Top 10 Recently Played Files):**
  - Sonic Soundstage Horizon rail below Audio Pulsing now exclusively features recently played audio files, automatically displaying the top 10 most recently played tracks in chronological order with original codec badges and seek progress.
- **Cinematic Video Horizon Up & Audio Pulsing Down:**
  - Re-architected All Media / Horizon layout: **Cinematic Video Horizon rail** is placed at the top of the screen ("going up") featuring 16:9 widescreen previews, resolution badges (4K HDR, 1080p, 720p), duration, and playback progress indicators.
  - Placed the **Audio Pulsing hero card** directly below the video horizon rail ("going down") with real-time reactive animated equalizer waves, lossless audio tags, and quick playback actions.
- **Default Horizon View Mode & Bento Cleanup:**
  - Made **Dual Horizon ("Horizon")** the primary default view mode in `BrowserPreferences` for instant unified video and audio immersion on launch.
  - Streamlined View Mode options dialog: removed "Bento" in favor of the unified "Horizon" view mode alongside Folder, Tree, and Library.


### 🌊 Visualizer & Seekbar Innovations
- **Samsung One UI 9.5 Aurora Frosted Glass Veil Wavy Visualizer:**
  - Implemented a multi-depth 3-tier wave curtain visualizer flowing directly above the elapsed track of the seekbar in both video and audio players.
  - Three distinct harmonic wave curtains react dynamically in real-time to music frequencies:
    1. **Ambient Deep Bass Veil (First Wave):** Sweeping, deep backdrop wave with 23.5dp elevated base height and low-frequency resonance.
    2. **Harmonic Mid Veil (Mid Wave):** Fluid rolling wave with 20.0dp elevated base height reacting to vocal and mid-range energy.
    3. **Lead Luminous Wave (Last Wave):** Crisp foreground wave with 15.5dp base height, vibrant track-tinted glow, and white liquid specular highlight core.
  - Real-time beat pulse impact, smooth spring dampening when paused or scrubbed, and expanded 70dp container clearance preventing any clipping during bass drops.
  - Tapers gracefully to zero height directly at the seekbar thumb/playhead.
- **9 Premier Seekbar Styles with Live Preferences Preview:**
  - Integrated 9 distinct seekbar styles in **Settings → Player Controls & Layout → Seekbar Style** with live interactive previews and real-time scrubbing/tap support:
    1. **Cyber Neon Laser (`SeekbarStyle.CyberLaser`):** Photonic laser beam track with active neon bloom glow corridor, dual-ring cyan thumb, and pulsing halo.
    2. **Frosted Capsule (`SeekbarStyle.FrostedCapsule`):** Modern pill-capsule container with a frosted glass backdrop, vibrant inner gradient fill, ambient rim edge illumination, and dynamic thumb bounce physics.
    3. **Sonic Waveform (`SeekbarStyle.SonicWaveform`):** High-density 50-band acoustic equalizer waveform bars with an illuminated needle playhead indicator.
    4. **Liquid Mercury (`SeekbarStyle.LiquidMercury`):** Metallic silver-chrome liquid fluid track with high-specular reflective sheen and floating viscous mercury droplet thumb.
    5. **Liquid Glass (`SeekbarStyle.Liquid`):** Frosted glass trough track with top specular highlight rim, optical groove depth, glowing active playback gradient, and floating liquid glass thumb with 8dp ambient drop shadow.
    6. **Wavy (`SeekbarStyle.Wavy`):** Fluid undulating sine-wave rail.
    7. **Thick (`SeekbarStyle.Thick`):** Bold 16dp rounded capsule seekbar with internal thumb indicator.
    8. **Slim (`SeekbarStyle.Slim`):** Sleek 10dp compact seekbar with dynamic end-cap geometry.
    9. **Normal (`SeekbarStyle.Normal`):** Classic refined Material seekbar with clean round thumb.

### 🎵 Audio Player & Ambient Art Architecture
- **Dual-Layer Ambient Cover Art Fill & Smart Ambient Arbitration:**
  - Full-screen ambient canvas that magnifies and heavily blurs the current album artwork across the entire display from status bar to navigation bar.
  - Automatically disables ambient light mesh gradients when Immersive artwork is active to prevent visual clashing and eliminate redundant palette extraction.
  - Seamless mutual exclusivity in Settings: enabling Immersive artwork automatically turns off Ambient Mode, and enabling Ambient Mode turns off Immersive artwork.
  - Paired with high-contrast vertical darkening scrims to maintain 100% legibility for track titles, lyrics, seekbar, and playback controls.
  - Floating 3D Hero Card: expanded 92% width card with a 24dp 3D drop shadow, top specular gradient highlight rim, and 32dp continuous corners.
- **Pure Audio Mini Player:**
  - Video playback cleanly finishes and closes on back navigation without morphing into a docked mini player. Mini player docking is exclusively reserved for music and audio playback.
- **Ergonomic Playback Controls:**
  - Relocated playback speed toggle to the bottom action row pill (alongside Shuffle, Repeat, and Background Playback) for effortless one-handed thumb reach.
  - Relocated track and chapter counter (`Track X / Y`) to the top header bar directly below `NOW PLAYING`.
  - Guaranteed persistent playlist / queue button visibility in landscape playback mode.
- **Refined Music Library & "Jump Back In":**
  - **Dynamic Listening Prioritization:** "Jump Back In" hero carousel dynamically ranks and displays most listened songs based on listening frequency, with fallback to library sort order.
  - **Minimalist Cover Art Presentation:** Removed play count multiplier badges (`2x`, `3x`) and audio codec badges (`FLAC`, `WAV`, `ALAC`, `OPUS`) from Jump Back In cards for clean, uninterrupted artwork display.
  - **High-Res Audio Badges:** Track items in list and grid views display audio fidelity badges (`FLAC`, `WAV`, `ALAC`, `OPUS`, `AAC`, `320K`) and glowing `PLAYING` indicators.
  - Rounded thumbnail drop shadows cleanly matching album artwork corner radius.
- **17 Online Lyrics Providers & Translation:**
  - Integrated 17 online lyrics databases (`lrc.red`, `BiniLyrics`, `BetterLyrics`, `PaxSenix`, `KuGou`, `LRCLIB`, `Musixmatch`, `Genius`, etc.) with word-synced and line-synced timing capability badges.
  - Individual and bulk provider toggles, PaxSenix API configuration, and foreign lyrics translation with customizable target language and display style.

### 🎬 Video Engine & Core Playback
- **libmpv 1.1.8 Core:** Native FFmpeg/mpv decoding stack with universal demuxer and codec support.
- **Hardware Acceleration:** Automated GPU decoding via `mediacodec` and `mediacodec-copy` with automatic recovery fallback.
- **High-Throughput Vulkan Pipeline:** Native Vulkan video rasterizer with OpenGL ES fallback.
- **High-Precision Video Scalers:** Bilinear, Bicubic, Spline36, Lanczos, and EWA Lanczos custom shaders.
- **Dynamic Ambient Letterbox Glow:** Real-time edge illumination sampled dynamically from video frames.
- **Battery Saver Mode:** Automatically drops to energy-efficient bilinear passes, limits CPU wakeups, and cuts GPU load when battery &le; 20%.
- **Aspect-Preserving Picture-in-Picture (PiP):** True locked landscape aspect ratio across queue advancements and track changes.

### 🎚️ Sound, Speed & Acoustics
- **Graphic Equalizer:** Dual-mode tone controls (Bass / Treble) and multi-band graphical EQ.
- **Spatializer & Stereo Widening:** Low-latency algorithmic stereo expansion for immersive headphone audio.
- **Intelligent Playback-Aware Sleep Timer:**
  - Countdown timer ticks exclusively while music is actively running, pausing when playback is paused.
  - 5-second gentle audio fade-out before graceful, crash-free app auto-close.
  - Live countdown badge in player header with estimated stop time and quick extension chips (+5m, +15m).
- **Configurable Volume Step:** Discrete volume step multiplier (1 to 10 steps per hardware key press) with clean digital pre-amplification boost up to +30 dB.
- **Pitch Correction:** Maintains natural harmonic pitch across speed adjustments from 0.25x to 4.0x.

### 🎨 Flagship Branding & Launcher Suite
- **Official Brand Identity: "Aura Aperture Disc":**
  - Luxury vinyl and acoustic aperture silhouette featuring an outer dim aura ring, inner solid disc, and negative-space playhead cutout in electric Acid Lime (`#D4FF00`) on nocturnal Stealth Carbon (`#0E1017`).
  - Tuned to 87% optical scale for balanced breathing room on home-screen launchers.
  - Synchronized across adaptive launcher icons, Android 12+ animated splash screens, Android 13+ Material You monochrome dynamic silhouettes, and legacy density raster mipmaps (`mdpi` through `xxxhdpi`).
- **Curated 10-Icon Elite Launcher Suite:**
  - Dedicated icon switcher in **Settings → Appearance → App icon** featuring 10 futuristic designs:
    1. **Aura Aperture Disc (Acid Lime):** Official default luxury aperture disc.
    2. **Stealth Shutter 'V':** High-voltage Neon Lime & Cyan apex chevron.
    3. **Kilo-Hertz Monolith:** Stepped frequency pillars ascending into a play apex.
    4. **Quantum Aperture:** Particle accelerator ring with focused play diamond.
    5. **Liquid Acoustic Droplet:** Organic resonance droplet with concentric frosted ripples.
    6. **Horizon Aero Blades (Crimson):** Aerodynamic dual media blades.
    7. **Aura Aperture Disc (Cyan):** Flagship vinyl silhouette in Electric Cyan.
    8. **Eclipse Halo (Cyan):** Glowing architectural halo with floating playhead (75% scale).
    9. **Eclipse Halo (Lime):** Glowing architectural halo with floating playhead (75% scale).
    10. **Supersonic Split Arrow:** Delta arrow sliced into 'V' and 'M' ripples (75% scale).
  - Responsive 2-column grid picker with live 132dp animated previews and instant one-tap switching.

### 💎 Interface & Fluid Aesthetics
- **Bento Fusion Interface (Futuristic Unified Studio):**
  - **Flagship Hero Spotlight Bento Card:**
    - Ambient liquid-glass card highlighting the latest active or in-progress media item.
    - Pulsing status indicator (`✦ NOW PULSING` for audio / `🎬 RESUME PLAYING` for videos).
    - Media thumbnail preview with specular play button overlay, title, and metadata chips.
    - **Live Harmonic Equalizer Waveform:** 20-band fluid sine-wave animated equalizer bars reacting in real time across primary and tertiary neon accents.
    - Integrated seek ribbon showing exact resume position and playback progress.
  - **Dual-Horizon Rails Architecture:**
    - **🎬 Cinematic Video Horizon Rail:** Upper horizontal carousel featuring 16:9 thumbnail previews, dynamic 4K/1080p resolution chips, duration pills, watched % seek indicators, and one-tap playback.
    - **🎵 Sonic Soundstage Horizon Rail:** Lower horizontal carousel featuring lossless audio cards with album artwork, FLAC/WAV/ALAC/OPUS badges, track duration, artist metadata, and one-tap playback.
    - **Interactive "Swipe Deck →" Shortcuts:** One-tap navigation from each rail header directly scrolls the swipeable pager into the full dedicated Videos or Music catalog view.
  - **New View Mode Option & Default (`FolderViewMode.BentoFusion` & `FolderViewMode.DualHorizon`):**
    - Added "Bento" and "Horizon" as top-level view mode options in the View Options dialog.
    - Set Bento Fusion as the app's default landing view mode on fresh start, immediately welcoming users to the futuristic studio canvas.
    - **Fluid Swipeable Bento Tabs:** Integrated `NavigationPager` with velocity-aware horizontal swipe gestures across the category tabs (**All Media**, **Videos**, and **Music**). Swiping smoothly shifts the segmented tab indicator, clears selections safely, and preserves separate scroll positions for each media category. Tapping any Bento quick tile or segmented button smoothly animates the pager to that tab.
- **Unified Video & Music Canvas (All-in-One Studio Page):**
  - Seamlessly unified Video and Music on the same screen within Media Library with instant category filtering:
    - **✦ All Media (`MediaLibraryType.All`):** Unified timeline displaying both video cards (with 16:9 thumbnails, duration chips, resolution, FPS) and music cards (with album cover art, lossless tags, audio track indicators) side-by-side.
    - **🎬 Videos:** Instant filter dedicated exclusively to video content.
    - **🎵 Music:** Instant filter dedicated exclusively to audio and lossless songs.
  - **Dynamic Item Counters:** Category capsules display live item counts (`All (142)`, `Videos (38)`, `Music (104)`).
  - **Auto-Activating Audio Indexing:** Selecting `All Media` or `Music` automatically activates audio browser scanning on the fly so music files appear immediately without requiring manual preference toggling.
  - **Polymorphic Playback Queue:** Tapping a video launches full video playback, while tapping a track launches audio playback, preserving the unified queue across `PlayerActivity` without stripping either media type.
  - **Adaptive Search & Empty States:** Intelligent search input placeholders ("Search media...", "Search videos...", "Search audio...") and empty states tailored to the active filter mode.
- **Material 3 Expressive & System-Wide Liquid Glass:**
  - Full dynamic color integration, OLED pure black theme, and expressive typography.
  - Frosted translucent glass surfaces, top-lit specular rim highlights, and ambient drop shadows across app bars, player pods, dialogs, and bento cards.
  - Connected shape morphing (`rememberConnectedShape`) across button presses.
- **6 Futuristic Flagship App Themes:**
  - **Stealth Acid Lime (Default):** High-contrast sports aesthetic on deep nocturnal carbon with electric Acid Lime accents.
  - **Electric Cyan:** Cyber-glow aesthetic on midnight oceanic void with luminous cyan highlights.
  - **Hyper Crimson:** Supersonic track velocity look on obsidian ruby with pure Rosso Corsa crimson.
  - **Cyber Magenta:** Synthwave neon energy on velvet void with vibrant laser magenta.
  - **Quantum Violet:** Deep luxury cosmic void with soft radiant amethyst violet.
  - **Solar Gold:** Warm studio analog aesthetic with liquid pure gold accents.
- **5 Glass UI App Themes:** CyberPrism, RossoPrism, AuroraMint, HoloOpal, and SolarAmber.
- **Slimline HUD Sliders:** Sleek 36dp capsule brightness and volume indicators with 18dp iconography and tabular metrics.
- **Global Scrollbar Hide Toggle:** Added "Hide scrollbar" preference in **Settings → Appearance** to completely hide the fast scrollbar across Home, Music, and all media browser screens.
- **Floating Navigation Bar with Harmonized Companion Search Button:**
  - Integrated a circular liquid glass floating search button beside the floating navigation pill, inspired by modern media player aesthetics.
  - Automatically matches and animates to the exact height and vertical alignment of the floating navigation pill: expands seamlessly when navigation bar labels are shown, and shrinks smoothly to 48dp when labels are hidden.
  - Automatically triggers search with instantaneous input field focus and soft keyboard display across library tabs (Home & Music).
  - Uncluttered Top Bar in Floating Mode: relocates the primary search entry point to the bottom thumb zone, keeping the top app bar clean and spacious.
  - Classic Legacy Mode Preservation: when "Legacy navigation bar" is enabled, the search button remains at its classic top bar location.
  - **Single-Shot Search Event Lifecycle:** Fixed an issue where closing search and browsing folders or switching between tabs would cause the search bar to automatically re-open upon returning to the Home tab. Handled search requests are now immediately consumed, cleared upon closing, and neutralized on tab changes.
- **Hide Navigation Bar Labels Toggle:**
  - Added "Hide navigation bar labels" preference in **Settings → Appearance** to display only icons without text labels across both floating pill and legacy navigation bars for an ultra-clean, minimalist aesthetic.
- **Comprehensive Player Control Button Size Slider (Player Layout):**
  - Added a dedicated "Player control button size" slider exclusively in **Settings → Player Controls & Layout** to smoothly scale playback controls between 70% and 140% (with 100% default reset indicator).
  - Full-surface scaling across:
    - **Video Player:** Center playback controls (Play/Pause, Skip Next/Prev), top-right action buttons, bottom-left & bottom-right control clusters, back button, unlock controls button, and drawer action tiles.
    - **Audio Player:** Center playback controls, top bar (Back button and Info button), bottom action row (Equalizer, Speed pill, Background Playback, Playlist / Up Next), shuffle/repeat toggles, and metadata action buttons.
    - **Live Settings Preview:** Dynamic real-time preview scaling in the Player Controls & Layout editor.
- **Interactive Bento Watch & Listen Analytics:** Clickable 7-day activity chart with separate video vs audio breakdowns, atomic session tracking, and 100% offline privacy (zero telemetry).

### ⚡ Ultra-Lightweight Architecture & Zero Bloat
- **Zero Analytics & Tracking:** Completely free of telemetry, background trackers, and analytics daemons.
- **Zero Google Play Services:** No Cast SDK or Play Services dependencies.
- **Stripped Heavy Bundled Fonts:** Uses system native `SansSerif` typography, shrinking font resource overhead by >90%.
- **Page-Aligned Native Packaging:** Uncompressed page-aligned `.so` packaging eliminating duplicate library extraction and halving installed storage footprint.
- **Dynamic Streaming Buffer:** Low-RAM buffer scaling preventing memory pressure on budget devices.
- **Native Subtitle Engine:** Android native stream decompression replacing heavy third-party archive binaries.
