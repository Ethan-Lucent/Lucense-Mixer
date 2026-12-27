<div align="center">
  <img src="docs/logo.png" alt="Lucense Mixer logo" width="96" height="96">
  <h1>Lucense Mixer</h1>
  <p><strong>Premiere-style Voice &amp; FX Timeline + Effortless Mix &amp; Master Studio for Windows and Linux.</strong><br>
  Cut voice takes with Razor, stitch 16 built-in SFX &amp; ambient noises, auto-duck music under speech, apply one-click <em>Auto-Balance</em> &amp; <em>Auto-Master</em>, and export broadcast-ready 24-bit masters.</p>
  <p>
    <a href="https://ethan-lucent.github.io/Lucense-Mixer/"><strong>Website &amp; Downloads</strong></a> ·
    <a href="https://github.com/Ethan-Lucent/Lucense-Mixer/releases"><strong>Pre-Releases</strong></a> ·
    <a href="https://github.com/Ethan-Lucent/Lucense"><strong>Lucense Player</strong></a> ·
    <a href="THIRD_PARTY_NOTICES.md"><strong>Credits</strong></a>
  </p>
</div>

---

## What's New in `v0.4.0-alpha.1`
- **Full Lucense Appearance & Theme Suite** — All **20 authentic Lucense dark/light theme families (40 presets, Ember default)** with paired split swatches, **Dark / Light** toggle, live **Custom HSV colour editor** (with `#RRGGBB` hex input & contrast readout), **Interface size** scaling (`90%–130%`), **Liquid Glass** floating frosted panes (with *See-through %* and *Colourful glow*), animated **Backdrops** (*Stars*, *Aurora*, *Fireflies*, *Snow*), and custom **Wallpaper** with dim control.
- **Built-in Delta Auto-Updater** — Mirrors Lucense Desktop's in-app updater: checks GitHub Releases at startup (toggleable in **Settings → About → Updates**), downloads only the changed files via HTTP Range requests, verifies CRC-32 & SHA-256 checksums, stages atomically with automatic backup & rollback, and restarts straight into the new version (with `pkexec` on Linux or UAC on Windows only when installed to a system folder).

## What's New in `v0.3.0-alpha.1`
- **Lucense-Style Sidebar & Bottom Transport Bar** — Mirrors Lucense Desktop's left navigation rail (`Home`, `Voice & Cuts`, `Sound FX`, `Mixer`, `Master`, `Export`, **"Your tracks"** quick list, and `Settings` footer; auto-collapses to compact icons below `1100px`) with a fixed bottom playback bar, subtle radial accent glow, and smooth page transitions.
- **Easy Mode by Default + Professional Mode Toggle in Settings** — Out of the box, Lucense Mixer stays uncluttered with plain-English macro sliders (*Warmth*, *Clarity*, *Punch*, *Space*, *Loudness*, *Brightness*, *Warmth & Polish*), big preset cards, and 1-click *Fix My Mix*, *Auto-Balance*, *Auto-Master*, *Voice Cleanup*, and *Duck Music Under Voice*. Flip **Professional Mode** ON in **Settings → General** (persisted) to unlock full parametric EQ bands, Noise Gate dB, De-Esser %, HPF Hz, compressor GR, Stereo Imager / Mono Bass `<120 Hz`, Brickwall Limiter Drive & True-Peak Ceiling, live BS.1770-4 LUFS & 48-band FFT spectrum, track locks, markers, and ripple delete.
- **Dedicated Pages** — Spacious **`Home`**, **`Voice & Cuts`** (Premiere-style timeline), **`Sound FX`** (searchable 16-sound library + custom media), **`Mixer`**, **`Master`**, **`Export`**, and tabbed **`Settings`** (with live visual theme swatches for all 12 Lucense palettes).
- **Premiere-Style Voice & FX Timeline** — Switch smoothly between **`Voice & Timeline`** and **`Mix & Master`** workspaces. Exact integer sample-frame editing with **Select (`V`)**, **Razor (`C`)**, **Split at Playhead (`Ctrl+K`)**, **Magnetic Snap (`S`)**, **Duplicate (`Ctrl+D`)**, **Ripple Delete (`Shift+Del`)**, **Named Markers (`M`)**, **Track Locks**, non-destructive edge trimming, fade-in/out handles, and **60-step Undo/Redo (`Ctrl+Z`/`Ctrl+Y`)**.
- **Built-in Procedural SFX & Ambient Noise Bin (16 sounds)** — Preview and 1-click stitch directly at the playhead with zero downloads:
  - *Transitions:* Cinematic Whoosh, Reverse Riser, Tape Stop, Glitch Zap, Sub Impact Boom, Broadcast Chime
  - *Ambient & Noises:* Warm Vinyl Crackle, Soft Rain, Studio Room Tone, Lo-Fi Tape Hiss, Wind Ambience, Radio Static Burst
  - *Voice & Utility:* Censor Beep (1 kHz), Camera Shutter, Pop Accent, Dramatic Heartbeat
  - Plus drop any custom `.wav/.mp3/.flac/.ogg/.m4a` file into the Media Bin and reuse it anywhere on the timeline.
- **Voice Cleanup & Character FX** — Smooth downward **Noise Gate**, dynamic split-band **De-Esser (6.8 kHz)**, and 7 character modes (**Clean**, **Broadcast**, **Radio / Walkie**, **Telephone**, **Megaphone**, **Lo-Fi Tape**, **Voice Echo**), plus *Podcast Voice*, *Radio Voice*, and *Ambient Bed* presets.
- **Essential Sound Auto-Ducking** — Detects speech regions across `Vocals` lanes and writes smooth volume ducking keyframes onto music beds automatically (ported from [FilmCraft](https://github.com/storytold/filmcraft)).
- **12 Authentic Lucense Themes** — *Ember* (default), *Ember Light*, *Black*, *Slate*, *Solarized*, *Nord*, *Catppuccin*, *Dracula*, *Tokyo Night*, *Rosé Pine*, *Gruvbox*, and *Everforest*.
- **Voice & FX Demo Session** — Instant multi-clip narrated demo with stitched SFX, vinyl crackle, named markers, and a ducking-ready music bed (alongside the 4-stem Synthwave Mix demo).

## Core Mixing & Mastering Engine
- **Drag & drop multi-track console** — WAV (8/16/24/32-bit & float), MP3, FLAC, OGG, AIFF built in, plus M4A, AAC, Opus, and WebM via system `ffmpeg`.
- **One-knob channel strip** — HPF, Noise Gate, De-Esser, Voice FX, 3-band musical EQ (`100 Hz` / `1.2 kHz` / `8 kHz`), soft-knee compressor with live GR readout, Mid/Side stereo width, reverb send, and 10 instant presets.
- **One-click Auto-Balance & Auto-Master** — Role-aware fader balancing targeting clean headroom, plus an iterative BS.1770-4 loudness analyzer targeting Streaming (`-14`), Club (`-9`), Warm (`-12`), Podcast (`-16`), or Transparent masters.
- **Real-time metering** — ITU-R BS.1770-4 Momentary / Short-Term / Integrated LUFS, 4× oversampled True Peak (`dBTP`), stereo peak LED bars, 48-band FFT spectrum, and instant **A/B Bypass (`B`)**.
- **2-Pass Offline Export** — Built-in **WAV 24-bit** and **WAV 16-bit** (plus **FLAC** & **MP3 320 kbps** with `ffmpeg`), verified with post-export LUFS & True Peak measurement.
- **`.lmix` v2 Session Files** — Saves multi-clip timelines, fades, automation curves, SFX preset references, markers, voice FX, and master rack settings (backwards-compatible with v1).

## Downloads
Grab the latest Windows or Linux build from the [Releases page](https://github.com/Ethan-Lucent/Lucense-Mixer/releases) or [ethan-lucent.github.io/Lucense-Mixer](https://ethan-lucent.github.io/Lucense-Mixer/).

| Platform | Package | Notes |
| --- | --- | --- |
| **Windows 10/11 (x64)** | `.msi` installer / portable `.zip` | Per-user install, no admin required |
| **Linux (x64)** | `.deb` / `.rpm` / portable `.tar.gz` | Ubuntu, Debian, Fedora, Arch & more |

> **Pre-release notice:** Windows installers are not yet code-signed — if SmartScreen appears, choose *More info → Run anyway*. Every release publishes `SHA256SUMS-*`.

## Keyboard Shortcuts
| Key | Action |
| --- | --- |
| `Space` | Play / Pause |
| `V` / `C` | Select Tool / Razor Tool |
| `Ctrl+K` | Split Clip at Playhead |
| `Ctrl+D` | Duplicate Selected Clip |
| `Delete` / `Shift+Delete` | Delete / Ripple Delete Selected Clip |
| `S` | Toggle Magnetic Snap |
| `M` | Add Marker at Playhead |
| `Ctrl+Z` / `Ctrl+Y` | Undo / Redo (`Ctrl+Shift+Z` also redoes) |
| `B` / `L` / `Home` | A/B Bypass / Loop / Return to Zero |
| `+` / `-` | Zoom Timeline In / Out |
| `Ctrl+S` | Save `.lmix` Project |

## Credits & Attribution
- **[FilmCraft](https://github.com/storytold/filmcraft)** by the ArtCraft Team & contributors — Dual-licensed under MIT or Apache-2.0 (used here under the **MIT License**). `AutoDucking.kt` is ported from `crates/audio-dsp/src/ducking.rs`, and the Premiere-style timeline/workspace/ducking workflow draws inspiration from FilmCraft. See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for the full notice and license text.
- **[Lucense](https://github.com/Ethan-Lucent/Lucense)** — MIT License. Color theme families and audio-first open-source philosophy.

## Build from Source
Requires **JDK 17+** (JDK 21 recommended):

```bash
git clone https://github.com/Ethan-Lucent/Lucense-Mixer.git
cd Lucense-Mixer
./gradlew test          # Run DSP, Timeline, Auto-Ducking, SFX & Project IO tests
./gradlew run           # Launch Lucense Mixer from source
./gradlew createDistributable
```

## License
MIT License — Copyright (c) 2026 [Ethan Lucent](https://github.com/Ethan-Lucent).
