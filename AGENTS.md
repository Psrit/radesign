# Agent notes

For coding agents working in this repository. The README is the user-facing
description of the same setup; this file is about how to work here without
leaving a mess behind.

## What is here

- `crates/radar-core` — the computation core, written in Rust and exposed to
  Kotlin through UniFFI.
- `android/` — the app (Kotlin, Jetpack Compose, Material 3). Its Gradle
  build compiles against generated code in `target/android-bindings/`, not
  against the Rust sources.
- `scripts/` — everything that needs a toolchain. All scripts are bash (Git
  Bash on Windows) and are run from the repository root.

## Before installing anything

Nothing is installed outside the repository without asking first.

- JDK, Android SDK and NDK, emulator and system image, and Gradle all come
  from `scripts/setup-tools.sh --prefix <dir>`. Before running it, ask the
  user two things: where the prefix should be (an absolute path without
  spaces or non-ASCII characters), and whether it should live inside the
  repository (`.tools/`, which is git-ignored) or somewhere else, such as
  `D:/android-tools`. Tell them the size: about 8.5 GB with the emulator and
  about 4 GB without, plus about 1 GB of dependencies that the first build
  downloads into the prefix.
- Installing means accepting the Android SDK licences, which
  `setup-tools.sh` does by itself. Say so when you propose running it.
- When `.env.local.<host>` exists in the repository root, a toolchain is
  already set up on this host. Use it. Do not install a second one, move
  it, or edit that file by hand.
- Leave alone what else the machine has: other JDKs, Android Studio's SDK,
  a WSL setup, shell profiles, the system PATH. The scripts take their
  locations from environment variables and from `.env.local*`; use those.
- Never write where this machine keeps its tools into a checked-in file —
  not into `android/gradle.properties`, not into the scripts. A setting
  that is true for one machine only belongs in `.env.local`, which is
  git-ignored and may branch on `$RADESIGN_HOST`.

## Commands

```bash
cargo test -p radar-core        # Rust unit tests
bash scripts/build-bindings.sh  # Kotlin bindings + arm64 library -> target/android-bindings/
bash scripts/build-app.sh       # debug APK -> android/app/build/outputs/apk/debug/app-debug.apk
bash scripts/release.sh         # signed release APK; asks for the keystore password
bash scripts/run-emulator.sh    # headless emulator, returns once it has booted
bash scripts/screenshot.sh      # installs the debug APK, opens the app, writes target/shots/*.png
```

- `build-bindings.sh` is needed after every change under `crates/`. A change
  that only touches Kotlin needs `build-app.sh` alone.
- Without arguments the scripts read `.env.local` and `.env.local.<host>`.
  Whatever you export yourself wins over both.
- On a slow network, each download source has a mirror variable; see “Slow
  network” in the README. Measured from mainland China in December 2026:
  Google's and Maven Central's servers are too slow for a first build, the
  mirrors listed in the README are fast.
- `release.sh` signs with the user's keystore and needs its password. Ask
  for it, or for permission to use `RADESIGN_KEYSTORE_PASSWORD` in CI. For a
  dry run, point `RADESIGN_KEYSTORE` at a throwaway keystore under
  `target/` and delete the APK afterwards.

## Checking a change to the UI

Build, boot, capture, then look at the pictures:

```bash
bash scripts/build-app.sh && bash scripts/run-emulator.sh && bash scripts/screenshot.sh
```

- `adb` is `$ANDROID_HOME/platform-tools/adb` and the emulator shows up as
  `emulator-5554`.
- Seen once on Windows: the emulator reports “Boot completed” in its log but
  never listens on its ports, so `run-emulator.sh` runs into its time-out.
  End the emulator process and run the script again.
- `run-emulator.sh` starts the emulator in the background and returns after
  the boot. If your environment stops background processes once a command
  returns, run it inside a task that stays alive for as long as you need
  the emulator.
- The emulator is a 540 x 1200 px phone at 210 dpi: tap coordinates must
  stay inside that. `screenshot.sh` derives its own from `wm size`.
- `adb shell input swipe` with a short duration is a fling and scrolls much
  further than the distance given. To move by a known amount, swipe slowly.
- `uiautomator dump` can fail silently and leave a stale `/sdcard/ui.xml`
  behind. Delete the file before dumping, or take a screenshot and tap
  coordinates seen in it.
- Pinch-to-zoom cannot be sent over adb. Report it as untested rather than
  tested.
- Stop the emulator afterwards: `adb -s emulator-5554 emu kill`.

## Git

- Never commit build products (`target/`, `*.apk`, anything under `android/`
  named `build/`, `.gradle/` or `.kotlin/`), secrets (`signing/`, keystores)
  or local settings (`.env.local*`, `.tools/`). Look at `git status` before
  every commit.
- Commit, tag, push and publish only when asked, and name the files first.
- Nothing produced here names the tool or agent behind it: no co-author
  trailers, no mention of AI in commit messages, pull requests, release
  notes, the README or comments.
- A release, when asked for one: raise `versionCode` and `versionName` in
  `android/app/build.gradle`, commit, tag `v<versionName>`, build with
  `scripts/release.sh`, attach the APK to the release.
- `.gitattributes` keeps `*.sh` in LF line endings; keep it that way when
  you write one, and keep the scripts working on Windows (Git Bash), Linux
  and macOS alike. On Windows git does not track the executable bit, so
  mark a new script with `git update-index --chmod=+x <file>` when adding
  it.
