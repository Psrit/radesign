# radesign

Radar design toolkit — waveform analysis, radar equation / detection
estimation, and antenna array patterns, with a Rust computation core and
native Android UI.

## Features

- **Waveform** — LFM / simple-pulse parameters and their derived metrics
  (resolution, ambiguity limits, gate spacing, speed resolution), with
  per-field unit pickers.
- **Radar** — monostatic max detection range, required single-pulse SNR
  (Albersheim), minimum detectable signal, and SNR at a reference range.
- **Antenna** — uniform planar array (UPA) patterns: element grid and
  spacing, amplitude taper (Uniform / Taylor n̄), beam steering, and
  directivity / HPBW / SLL. The full spherical pattern is rendered as an
  interactive 3-D surface (OpenGL ES: drag to orbit, pinch to zoom with
  grid refinement, double-tap to reset).

All numeric results come from the Rust core (`crates/radar-core`) through
UniFFI; the Android app is pure presentation (Jetpack Compose,
Material 3).

### Conventions

- The array face lies in the **x–z plane**: **+x** right (viewed from
  behind the array, looking along the boresight), **+z** up along the
  face, **+y** the broadside normal — a right-handed frame.
- **Azimuth** is measured from **+y (boresight)** in the horizontal x–y
  plane, positive toward **+x**; **elevation** from the horizontal plane,
  positive toward **+z**.
- Direction vector: `d̂ = (sin az·cos el, cos az·cos el, sin el)`;
  gain = `|AF_x(l − l0)·AF_z(n − n0)|²` with `l = sin az·cos el`,
  `n = sin el`.
- HPBW/SLL are measured on the principal planes through the steered
  boresight; the −3 dB width is steering-invariant in direction-cosine
  space and converted through `asin` about the steered center, so the
  reported beamwidth **broadens by ≈ 1/cos θ₀** off broadside.
- Directivity integrates the pattern over the **forward hemisphere**
  (equivalent to a reflector-backed aperture).
- Detection thresholds use **Albersheim's equation**; the Taylor taper
  follows the `taylorwin` formulation (verified against
  `scipy.signal.windows.taylor`).
- Every metric row has an ⓘ card with the defining formula and a
  symbol-by-symbol glossary (inline LaTeX via JLaTeXMath).

## Build

Requires WSL Ubuntu with the vistra toolchain layout
(`~/.local/share/vistra-android-tools`: NDK r30, Gradle 8.11.1, JDK 21)
and the Rust `aarch64-linux-android` target.

```bash
# 1. Rust tests
cargo test -p radar-core

# 2. Regenerate UniFFI bindings + .so (whenever Rust code changes)
scripts/build-bindings.sh

# 3. Debug APK
target/build-app.sh

# 4. Signed release APK (creates signing/radesign-release.jks on first
#    use and prompts for the keystore password)
scripts/release.sh
```

The keystore is git-ignored — keep it safe; losing it means you can never
update the app with the same signature.

## Emulator workflow

```bash
bash scripts/run-emulator.sh     # headless boot (needs kvm group membership)
bash scripts/screenshot.sh       # install + launch + screenshot all tabs
```

The AVD (`Vistra_API_35`) has a disposable PIN: `1234` — the screenshot
script unlocks it before launching.

## License

This project is licensed under the [Apache License 2.0](LICENSE).
Third-party components and their licenses are listed inside the app
(title-bar ⓘ → 开源许可): UniFFI (MPL-2.0), JNA (Apache-2.0, chosen from its
dual license), libffi (MIT), Jetpack Compose & AndroidX (Apache-2.0), the
Kotlin standard library (Apache-2.0), the Inter font (OFL-1.1), and
JLaTeXMath with jlatexmath-android (GPL-2.0 with Classpath exception).
