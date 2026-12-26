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

### Prerequisites

| Tool | Version | Role |
| --- | --- | --- |
| JDK | 21 | Runs Gradle and the SDK tools |
| Android SDK | platform 36, build-tools 35.0.0, platform-tools | The APK build (`ANDROID_HOME`) |
| Android NDK | 30.0.16248370 (r30) | The clang that links the Rust library for Android (`ANDROID_NDK_HOME`) |
| Rust | stable, with the `aarch64-linux-android` target | `crates/radar-core` |
| Gradle | 8.11.1 | The Android build (a wrapper is checked in as well) |

**One directory, one command.** `scripts/setup-tools.sh` puts everything
except Rust into a directory of your choice — no system locations, no
administrator rights:

```bash
bash scripts/setup-tools.sh --prefix D:/android-tools                 # Windows, from Git Bash
bash scripts/setup-tools.sh --prefix "$HOME/.local/android-tools"     # Linux, macOS
bash scripts/setup-tools.sh --prefix D:/android-tools --no-emulator   # without the emulator
```

It needs bash, curl, unzip and [rustup](https://rustup.rs) — it adds the Rust
target itself — and accepts the Android SDK licences on your behalf. Expect
about 8.5 GB with the emulator and about 4 GB without, after the first build.
The prefix must be an absolute path without spaces or non-ASCII characters;
to keep it inside the repository, use `.tools/`, which is git-ignored.

The locations then live in `.env.local.<host>` (git-ignored), and every
script below reads them from there. To remove the toolchain, delete the
prefix and that file.

**Or use what is already on the machine** — Android Studio's SDK, a JDK from
winget, brew or apt, and so on. The scripts follow the usual variables,
set in the environment or in `.env.local` (git-ignored):

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_NDK_HOME=/path/to/android-sdk/ndk/30.0.16248370
```

Gradle is the executable named by `$GRADLE`, if there is one, and otherwise
the wrapper checked in under `android/`.

#### Slow network

`setup-tools.sh` makes every download itself, with curl, and checks each file
against a checksum from its publisher, so a mirror can stand in for any of
the download hosts. Measured from mainland China, these turn a full install
and a first build into minutes instead of hours:

```bash
export RADESIGN_ANDROID_MIRROR=https://mirrors.cloud.tencent.com/AndroidSDK                    # for dl.google.com/android/repository
export RADESIGN_GRADLE_MIRROR=https://mirrors.cloud.tencent.com/gradle                         # for services.gradle.org/distributions
export RADESIGN_MAVEN_MIRROR=https://mirrors.cloud.tencent.com/nexus/repository/maven-public  # Google Maven + Maven Central, for Gradle
export RADESIGN_JDK_URL=https://repo.huaweicloud.com/openjdk/21.0.2/openjdk-21.0.2_windows-x64_bin.zip
export RADESIGN_JDK_SHA256=<its SHA-256, from jdk.java.net>
export RUSTUP_DIST_SERVER=https://mirrors.huaweicloud.com/rustup                             # rustup's own variable
bash scripts/setup-tools.sh --prefix D:/android-tools
```

`RADESIGN_MAVEN_MIRROR` is remembered in `.env.local.<host>` and applied to
the builds that follow. The usual proxy variables (`https_proxy=...`) work as
well.

### Building

```bash
cargo test -p radar-core

bash scripts/build-bindings.sh   # Kotlin bindings + the Rust library for Android; after changes under crates/
bash scripts/build-app.sh        # debug APK -> android/app/build/outputs/apk/debug/app-debug.apk
bash scripts/release.sh          # signed release APK; asks for the keystore password
```

`release.sh` creates `signing/radesign-release.jks` the first time. The
keystore is git-ignored — keep it safe; losing it means you can never update
the app with the same signature. For CI, the password and paths can come from
`RADESIGN_KEYSTORE_PASSWORD`, `RADESIGN_KEYSTORE` and `RADESIGN_KEY_ALIAS`.

**Platforms.** All of this is plain bash and runs on Windows (Git Bash),
Linux and macOS alike; WSL is not required. It has been exercised on Windows
11 and on Linux x86_64 (Ubuntu 24.04, under WSL 2), not yet on macOS. The
local settings are per host, so one checkout can serve several systems.

## Emulator

`setup-tools.sh` also creates a small phone to try the app on: the AVD
`radesign_api35` (API 35, an x86_64 image with ARM translation, since the
app ships `arm64-v8a` only), 540 x 1200 px at 210 dpi.

```bash
bash scripts/run-emulator.sh     # headless; returns once it has booted
bash scripts/screenshot.sh       # installs the debug APK, opens the app, writes target/shots/*.png
adb -s emulator-5554 emu kill    # stop it
```

`adb` is `$ANDROID_HOME/platform-tools/adb`. To use another AVD, pass its name
(`scripts/run-emulator.sh <name>`) or set `RADESIGN_AVD`; on Linux the
emulator needs KVM.

## License

This project is licensed under the [Apache License 2.0](LICENSE).
Third-party components and their licenses are listed inside the app
(side drawer → Open-source licenses): UniFFI (MPL-2.0), JNA (Apache-2.0, chosen from its
dual license), libffi (MIT), Jetpack Compose & AndroidX (Apache-2.0), the
Kotlin standard library (Apache-2.0), the Inter font (OFL-1.1), and
JLaTeXMath with jlatexmath-android (GPL-2.0 with Classpath exception).
