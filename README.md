<div align="center">
  <img src="docs/logo.png" alt="Lucense Mixer logo" width="96" height="96">
  <h1>Lucense Mixer</h1>
  <p><strong>Effortless open-source Mix &amp; Master studio for Windows and Linux.</strong><br>
  Drop in your tracks or Lucense AI stems, click <em>Auto-Balance</em> and <em>Auto-Master</em>, tweak with musical one-knob controls, and export broadcast-ready masters in seconds.</p>
  <p>
    <a href="https://ethan-lucent.github.io/Lucense-Mixer/"><strong>Website &amp; Downloads</strong></a> ·
    <a href="https://github.com/Ethan-Lucent/Lucense-Mixer/releases"><strong>Pre-Releases</strong></a> ·
    <a href="https://github.com/Ethan-Lucent/Lucense"><strong>Lucense Player</strong></a>
  </p>
</div>

---

## Why Lucense Mixer?
Traditional DAWs bury basic mixing and mastering behind dozens of menus, tiny knobs, and paid plugins. **Lucense Mixer** strips that away into a single fast, zero-telemetry desktop window built with Kotlin and Compose Multiplatform (sharing the same philosophy and **Ember** aesthetic as [Lucense](https://github.com/Ethan-Lucent/Lucense)):

- **Drag & drop multi-track console** — WAV (8/16/24/32-bit & float), MP3, FLAC, OGG, AIFF built in, plus M4A, AAC, Opus, and WebM via system `ffmpeg`.
- **Built-in 4-Stem Demo Session** — Click *Load Demo Session* to try mixing & mastering right away without hunting for audio files.
- **One-knob channel strip** — Clean-up HPF, 3-band musical EQ (`100 Hz` / `1.2 kHz` / `8 kHz`), soft-knee musical compressor with live GR readout, Mid/Side stereo width, reverb send, and 7 instant presets (*Vocal Presence*, *Punchy Drums*, *Tight Bass*, *Warm Keys*, *Air & Sparkle*, *Acoustic Clean*, *Flat*).
- **One-click Auto-Balance & Auto-Master** — Role-aware fader balancing targeting clean headroom, plus an iterative BS.1770-4 loudness analyzer that tunes EQ, Glue, Warmth, and Limiter Drive to hit your target LUFS within `±0.5 LU`.
- **Studio Master Rack** — 5 target presets (*Streaming `-14`*, *Club `-9`*, *Warm Analog `-12`*, *Podcast `-16`*, *Transparent*), 4-band EQ + Tilt, Glue Bus Compressor, Tape Warmth saturation, Stereo Imager with **Mono Bass (`<120 Hz`)**, and a **4 ms Lookahead Brickwall True-Peak Limiter**.
- **Real-time metering** — ITU-R BS.1770-4 Momentary / Short-Term / Integrated LUFS, 4× oversampled True Peak (`dBTP`), stereo peak LED bars, and a 48-band logarithmic FFT spectrum analyzer.
- **Instant A/B Bypass (`B`)** — Compare your raw unmastered mix against the mastered output with zero lag.
- **2-Pass Offline Export** — Built-in **WAV 24-bit** and **WAV 16-bit** export (plus **FLAC** & **MP3 320 kbps** when `ffmpeg` is installed), complete with post-export LUFS & True Peak verification.
- **Save & resume `.lmix` sessions** — Lightweight JSON project files preserving track roles, EQ, dynamics, sends, and master rack settings.
- **5 Lucense themes** — *Ember* (default), *Black*, *Slate*, *Solarized*, and *Nord*.

## Downloads
Grab the latest Windows or Linux build from the [Releases page](https://github.com/Ethan-Lucent/Lucense-Mixer/releases) or [ethan-lucent.github.io/Lucense-Mixer](https://ethan-lucent.github.io/Lucense-Mixer/).

| Platform | Package | Notes |
| --- | --- | --- |
| **Windows 10/11 (x64)** | `.msi` installer / portable `.zip` | Per-user install, no admin required |
| **Linux (x64)** | `.deb` / `.rpm` / portable `.tar.gz` | Ubuntu, Debian, Fedora, Arch & more |

> **Pre-release notice:** `v0.1.0-alpha.1` is the first public pre-release. Windows installers are not yet code-signed — if SmartScreen appears, choose *More info → Run anyway*. Every release publishes `SHA256SUMS-*`.

## Keyboard Shortcuts
| Key | Action |
| --- | --- |
| `Space` | Play / Pause |
| `B` | Toggle A/B Master Bypass |
| `L` | Toggle Loop |
| `Home` | Return to Zero |
| Double-click fader | Reset to `0.0 dB` |

## Build from Source
Requires **JDK 17+** (JDK 21 recommended):

```bash
git clone https://github.com/Ethan-Lucent/Lucense-Mixer.git
cd Lucense-Mixer
./gradlew test          # Run DSP, Loudness, Auto-Master & Project IO tests
./gradlew run           # Launch Lucense Mixer from source
./gradlew createDistributable
```

## License
MIT License — Copyright (c) 2026 [Ethan Lucent](https://github.com/Ethan-Lucent).
