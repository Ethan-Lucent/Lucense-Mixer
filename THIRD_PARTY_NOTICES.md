# Third-Party Notices & Attribution

Lucense Mixer is licensed under the MIT License (`LICENSE`). It incorporates code ported from, and design patterns inspired by, the following open-source projects.

---

## FilmCraft (ArtCraft Team)

- **Source:** https://github.com/storytold/filmcraft
- **Copyright:** Copyright (c) 2026 ArtCraft Team and the FilmCraft contributors.
- **License:** Dual-licensed under the MIT License or the Apache License, Version 2.0, at your option.
- **Option chosen by Lucense Mixer:** MIT License.

### What was used
1. **Direct code port:** `src/main/kotlin/com/lucense/mixer/dsp/AutoDucking.kt` is a Kotlin port of FilmCraft's `crates/audio-dsp/src/ducking.rs` (prefix-sum RMS envelope calculation, gap-bridged activity detection, sensitivity mapping, and ramp-merging ducking keyframe generation).
2. **Design & workflow inspiration:** The Premiere-style non-linear voice timeline workspace, Select (`V`) / Razor (`C`) toolstrip, clip fade/transition alignment concepts, Essential Sound auto-ducking controls, and workspace switcher draw inspiration from FilmCraft's editing and audio workspaces.

### Trademark notice
The ArtCraft name, wordmark, and logos are trademarks of the ArtCraft Team and are **not** open source and **not** used in Lucense Mixer.

### MIT License (FilmCraft)
```
MIT License

Copyright (c) 2026 ArtCraft Team and the FilmCraft contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Lucense

- **Source:** https://github.com/Ethan-Lucent/Lucense
- **License:** MIT License
- Color theme families (`Ember`, `Ember Light`, `Black`, `Slate`, `Solarized`, `Nord`, `Catppuccin`, `Dracula`, `Tokyo Night`, `Rosé Pine`, `Gruvbox`, `Everforest`) and product design heritage follow Lucense's `docs/THEMES.md`.

---

## Core Runtime & Libraries

- **Kotlin & Kotlin Coroutines** — Apache License 2.0
- **Compose Multiplatform / Material 3 / Skiko** — Apache License 2.0
- **MP3SPI / VorbisSPI / JFLAC** — LGPL-2.1
- **org.json (`json`)** — Public Domain / JSON License
- **JUnit 5** (test scope) — Eclipse Public License 2.0
