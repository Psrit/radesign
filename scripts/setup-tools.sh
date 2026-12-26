#!/usr/bin/env bash
# Install this project's toolchain into one prefix directory:
#
#   JDK 21                       <prefix>/jdk
#   Gradle                       <prefix>/gradle-<version>
#   Android SDK                  <prefix>/android-sdk
#                                platform-tools, build-tools, the platform, the
#                                newest stable NDK and, unless --no-emulator is
#                                given, the emulator and a system image
#   AVD radesign_api35           <prefix>/android-user   (skipped by --no-emulator)
#   what the tools keep at home  <prefix>/android-user, <prefix>/gradle-cache
#
# Usage:
#   scripts/setup-tools.sh --prefix <dir> [--no-emulator] [--ndk <version>]
#
# <dir> must be an absolute path without spaces or non-ASCII characters, and
# must be new, empty, or a prefix this script created before. No administrator
# rights are needed. Needs curl and unzip, and rustup (https://rustup.rs) for
# the Rust target, which goes to the rustup home directory instead. The Android
# SDK licences are accepted automatically. Running this again only repeats
# whatever is missing.
#
# The locations are then written to .env.local.<host> in the repository root
# (git-ignored), where the other scripts read their defaults from.
#
# Every download is made here, with curl, and checked against the checksum its
# publisher gives: Adoptium's for the JDK, Google's for the Android SDK,
# Gradle's for Gradle.
#
# Slow network? Everything honours the usual proxy variables (https_proxy=...),
# rustup has RUSTUP_DIST_SERVER, and these variables switch to mirrors instead
# — for example the ones at mirrors.cloud.tencent.com:
#   RADESIGN_JDK_URL           another JDK 21 archive (.zip or .tar.gz)
#   RADESIGN_JDK_SHA256        its checksum, for when RADESIGN_JDK_URL is used
#   RADESIGN_ANDROID_MIRROR    mirror of https://dl.google.com/android/repository/
#   RADESIGN_GRADLE_MIRROR     mirror of https://services.gradle.org/distributions/
#   RADESIGN_MAVEN_MIRROR      one repository serving both Google Maven and
#                              Maven Central; remembered for the later builds
set -euo pipefail

. "$(dirname -- "${BASH_SOURCE[0]}")/common.sh"

die() { radesign_die "$@"; }
usage() { sed -n '/^# Usage:/,/^#$/s/^# \{0,1\}//p' "${BASH_SOURCE[0]}"; }

# What android/app/build.gradle needs: compileSdk, and the build-tools version
# that the Android Gradle Plugin uses by default.
build_tools=35.0.0
platform=android-36
system_image='system-images;android-35;google_apis;x86_64'

avd=radesign_api35
# A small phone: 411 x 914 dp.
avd_width=540 avd_height=1200 avd_density=210

# Command-line tools are pinned to the last release whose sdkmanager is the
# long-standing tool; later ones only forward to its successor, the Android
# CLI. The SHA-1 sums are from Google's package index.
case "$RADESIGN_HOST" in
    windows) clt=commandlinetools-win-15859902_latest.zip;   clt_sha1=b9862337a13e2809a5159dc3a08d058091bd59f6 ;;
    linux)   clt=commandlinetools-linux-15859902_latest.zip; clt_sha1=040d3996a65543d22ec4bf73e4c37aa37a8d4af4 ;;
    macos)   clt=commandlinetools-mac-14742923_latest.zip;   clt_sha1=cc27cca4b84bfdbc7df17e3d0a01d0c640d8ee71 ;;
esac
# The same hosts, as the SDK manifests spell them, and the CPU.
case "$RADESIGN_HOST" in windows) sdk_os=windows ;; macos) sdk_os=macosx ;; *) sdk_os=linux ;; esac
case "$(uname -m)" in
    x86_64|amd64) sdk_arch=x64 ;;
    aarch64|arm64) sdk_arch=aarch64 ;;
    *) die "unsupported CPU architecture: $(uname -m)" ;;
esac

prefix=; with_emulator=1; ndk_version=
while [ $# -gt 0 ]; do
    case "$1" in
        --prefix)      prefix=${2:-}; [ -n "$prefix" ] || die "--prefix needs a directory"; shift 2 ;;
        --prefix=*)    prefix=${1#*=}; shift ;;
        --no-emulator) with_emulator=0; shift ;;
        --ndk)         ndk_version=${2:-}; [ -n "$ndk_version" ] || die "--ndk needs a version"; shift 2 ;;
        -h|--help)     usage; exit 0 ;;
        *) echo "error: unknown argument: $1" >&2; usage >&2; exit 1 ;;
    esac
done
[ -n "$prefix" ] || { echo "error: --prefix <dir> is required" >&2; usage >&2; exit 1; }

# Anything outside printable ASCII, a space, or a quote breaks the NDK
# toolchain or the generated .env.local.<host>.
if LC_ALL=C grep -q "[^!-~']" <<<"$prefix"; then
    die "--prefix must contain only ASCII characters and no spaces or quotes: $prefix"
fi
case "$prefix" in
    /*|[A-Za-z]:[\\/]*|[A-Za-z]:) ;;
    *) die "--prefix must be an absolute path: $prefix" ;;
esac

mkdir -p -- "$prefix"
prefix="$(cd -- "$prefix" && pwd)"
marker="$prefix/.radesign-tools"
if [ ! -e "$marker" ] && [ -n "$(ls -A "$prefix")" ]; then
    die "$prefix is not empty and was not created by this script — pass a new or empty --prefix"
fi
: > "$marker"

jdk="$prefix/jdk"
sdk="$prefix/android-sdk"
tools="$sdk/cmdline-tools/latest"
user_dir="$prefix/android-user"
gradle_cache="$prefix/gradle-cache"
log="$prefix/setup-tools.log"
downloads="$prefix/.downloads"
mkdir -p "$downloads"

say() { printf '\n== %s\n' "$*"; }

fail() {
    echo "error: $1 failed. Last lines of $log:" >&2
    tail -n 30 "$log" >&2
    exit 1
}

# logged CMD...: run CMD with its output appended to the log; returns its status.
logged() {
    printf '\n$ %s\n' "$*" >> "$log"
    "$@" >> "$log" 2>&1
}

# run "what" CMD...: like logged, but the output is shown as well, and a
# failure ends the script after repeating the last lines of the log.
run() {
    local what=$1; shift
    printf '\n$ %s\n' "$*" >> "$log"
    if ! "$@" 2>&1 | tee -a "$log"; then
        fail "$what"
    fi
}

# fetch URL FILE [SIZE]: download to FILE unless it is already there — and,
# given SIZE, complete. An interrupted download continues where it stopped.
fetch() {
    local attempt status
    if [ -s "$2" ] && { [ -z "${3:-}" ] || [ "$(wc -c < "$2")" -eq "$3" ]; }; then
        return 0
    fi
    echo "downloading $1"
    for attempt in 1 2 3 4 5; do
        if logged curl -fL --connect-timeout 20 --retry 3 --retry-delay 3 -C - -sS -o "$2" "$1"; then
            return 0
        else
            status=$?
        fi
        [ "$status" = 33 ] && rm -f -- "$2"   # the server cannot resume: start over
        sleep 3
    done
    fail "download of $1"
}

# digest_of sha1|sha256 FILE
digest_of() {
    if command -v "$1sum" >/dev/null 2>&1; then "$1sum" "$2" | cut -d' ' -f1
    else shasum -a "${1#sha}" "$2" | cut -d' ' -f1; fi
}

# check_digest FILE ALGORITHM EXPECTED WHAT: remove FILE when it does not match.
check_digest() {
    [ "$(digest_of "$2" "$1")" = "$3" ] && return 0
    rm -f -- "$1"
    die "$4: checksum mismatch, the archive was removed — download again"
}

# A path the way native programs want it (C:\... on Windows); else unchanged.
native_path() {
    if [ "$RADESIGN_HOST" = windows ]; then cygpath -w "$1"; else printf '%s\n' "$1"; fi
}

# A directory as a file: URL, with a trailing slash.
file_url() {
    local p
    p=$(native_path "$1")
    printf 'file:///%s/\n' "${p//\\//}"
}

# move SRC DST. On Windows a freshly unpacked tree can be locked for a few
# seconds (antivirus scanning the new binaries), so keep retrying the rename.
move() {
    local i
    for i in $(seq 1 15); do
        mv -- "$1" "$2" 2>/dev/null && return 0
        sleep 2
    done
    mv -- "$1" "$2"   # one last try, this time loudly
}

# ---------------------------------------------------------------------------
say "JDK 21 -> $jdk"
if [ ! -x "$jdk/bin/java$RADESIGN_EXE" ]; then
    if [ -n "${RADESIGN_JDK_URL:-}" ]; then
        jdk_url=$RADESIGN_JDK_URL
    else
        case "$RADESIGN_HOST" in windows) os=windows ;; macos) os=mac ;; *) os=linux ;; esac
        # Adoptium answers with a redirect to the GitHub release; the checksum
        # file sits next to the archive there.
        jdk_url=$(curl -fsS --connect-timeout 20 -o /dev/null -w '%{redirect_url}' \
            "https://api.adoptium.net/v3/binary/latest/21/ga/$os/$sdk_arch/jdk/hotspot/normal/eclipse") \
            || die "cannot resolve the JDK download (network?) — or set RADESIGN_JDK_URL"
        RADESIGN_JDK_SHA256=$(curl -fsSL --connect-timeout 20 "$jdk_url.sha256.txt" | cut -d' ' -f1) \
            || die "cannot fetch the JDK checksum for $jdk_url"
    fi
    archive="$downloads/$(basename "${jdk_url%%\?*}")"
    fetch "$jdk_url" "$archive"
    if [ -n "${RADESIGN_JDK_SHA256:-}" ]; then
        check_digest "$archive" sha256 "$RADESIGN_JDK_SHA256" "$jdk_url"
    fi
    mkdir -p "$downloads/jdk"
    case "$jdk_url" in
        *.zip) run "unpack the JDK" unzip -q "$archive" -d "$downloads/jdk" ;;
        *)     run "unpack the JDK" tar -xzf "$archive" -C "$downloads/jdk" ;;
    esac
    top="$downloads/jdk"
    [ -d "$top/bin" ] || top="$(ls -d "$downloads/jdk"/*/ | head -n 1)"
    [ -x "$top/bin/java$RADESIGN_EXE" ] || die "unexpected JDK archive layout"
    move "${top%/}" "$jdk"
    rmdir "$downloads/jdk" 2>/dev/null || true
fi

export JAVA_HOME ANDROID_HOME ANDROID_USER_HOME
JAVA_HOME="$(native_path "$jdk")"
ANDROID_HOME="$(native_path "$sdk")"
ANDROID_USER_HOME="$(native_path "$user_dir")"
mkdir -p "$user_dir"

# ---------------------------------------------------------------------------
say "Android command-line tools -> $tools"
android_base=${RADESIGN_ANDROID_MIRROR:-https://dl.google.com/android/repository}
android_base=${android_base%/}
if [ ! -f "$tools/lib/sdkmanager-classpath.jar" ]; then
    archive="$downloads/$clt"
    fetch "$android_base/$clt" "$archive"
    check_digest "$archive" sha1 "$clt_sha1" "$clt"
    rm -rf "$downloads/clt"
    mkdir -p "$downloads/clt" "$sdk/cmdline-tools"
    run "unpack the command-line tools" unzip -q "$archive" -d "$downloads/clt"
    [ -f "$downloads/clt/cmdline-tools/lib/sdkmanager-classpath.jar" ] || die "unexpected layout in $clt"
    move "$downloads/clt/cmdline-tools" "$tools"
    rmdir "$downloads/clt" 2>/dev/null || true
fi

# sdkmanager and avdmanager, run the way their launcher scripts run them.
java="$jdk/bin/java$RADESIGN_EXE"
SDKM() {
    "$java" -classpath "$(native_path "$tools/lib/sdkmanager-classpath.jar")" \
        com.android.sdklib.tool.sdkmanager.SdkManagerCli --sdk_root="$ANDROID_HOME" "$@"
}
AVDM() {
    "$java" -Dcom.android.sdkmanager.toolsdir="$(native_path "$tools")" \
        -classpath "$(native_path "$tools/lib/avdmanager-classpath.jar")" \
        com.android.sdklib.tool.AvdManagerCli "$@"
}

# ---------------------------------------------------------------------------
# The SDK manifests and the package archives are copied here first, with curl,
# and the archives are checked against the checksums in the manifests. Then
# sdkmanager installs from that copy and does not download anything itself.
repo="$downloads/repository"
say "Android SDK manifests -> $repo"
mkdir -p "$repo"

# get_manifest RELATIVE-URL: copy one manifest; false when the server has none.
get_manifest() {
    local dst=$repo/$1 attempt
    [ -s "$dst" ] && return 0
    mkdir -p "$(dirname -- "$dst")"
    for attempt in 1 2 3; do
        if curl -fsSL --connect-timeout 20 -o "$dst.part" "$android_base/$1" 2>/dev/null; then
            mv -f "$dst.part" "$dst"
            return 0
        fi
        sleep 2
    done
    rm -f "$dst.part"
    return 1
}
# manifest_refs FILE...: the manifests that these manifests point to.
manifest_refs() {
    cat -- "$@" | tr -d '\r' | grep -a -o -E '<url>[^<]+\.xml</url>' |
        sed -e 's/^<url>//' -e 's#</url>$##' | sort -u
}

manifests=
for rel in repository2-3.xml repository2-4.xml addons_list-{3..9}.xml; do
    get_manifest "$rel" && manifests="$manifests$repo/$rel "
done
[ -n "$manifests" ] || die "cannot download the Android SDK manifests from $android_base"
# System images and add-ons have manifests of their own.
for _ in 1 2; do
    for rel in $(manifest_refs $manifests); do
        [ -s "$repo/$rel" ] || { get_manifest "$rel" && manifests="$manifests$repo/$rel "; }
    done
done

export SDK_TEST_BASE_URL   # the base sdkmanager resolves every manifest and archive URL against
SDK_TEST_BASE_URL=$(file_url "$repo")

# archives_for PACKAGE: the archives of the stable channel that fit this host,
# one "DIRECTORY URL SIZE SHA1" per line.
archives_for() {
    local m
    (cd "$repo" && find . -name '*.xml' | sort) | while IFS= read -r m; do
        tr -d '\r' < "$repo/$m" | awk -v want="$1" -v os="$sdk_os" -v arch="$sdk_arch" -v dir="$(dirname "$m")" '
            /<remotePackage /  { path = ""; chan = 0
                                 if (match($0, /path="[^"]*"/)) path = substr($0, RSTART + 6, RLENGTH - 7) }
            /<channelRef /     { if (match($0, /channel-[0-9]+/)) chan = substr($0, RSTART + 8, RLENGTH - 8) + 0 }
            /<legacyPackage |<localPackage / { path = "" }
            /<archive>/        { url = size = sha1 = hos = harch = hbits = "" }
            /<url>/            { gsub(/^[^>]*>|<\/url>.*$/, ""); url = $0 }
            /<size>/           { gsub(/^[^>]*>|<\/size>.*$/, ""); size = $0 }
            /<checksum/        { gsub(/^[^>]*>|<\/checksum>.*$/, ""); sha1 = $0 }
            /<host-os>/        { gsub(/^[^>]*>|<\/host-os>.*$/, ""); hos = $0 }
            /<host-arch>/      { gsub(/^[^>]*>|<\/host-arch>.*$/, ""); harch = $0 }
            /<host-bits>/      { gsub(/^[^>]*>|<\/host-bits>.*$/, ""); hbits = $0 }
            /<\/archive>/ {
                if (path == want && chan == 0 && url != "" && sha1 != "" &&
                    (hos == "" || hos == os) && (harch == "" || harch == arch) && (hbits == "" || hbits == 64))
                    print dir, url, size, sha1
            }'
    done | sort -u
}

# get_archives PACKAGE...: fetch what sdkmanager will install for these packages.
get_archives() {
    local pkg dir url size sha1
    for pkg in "$@"; do
        archives_for "$pkg" > "$downloads/archives"
        [ -s "$downloads/archives" ] ||
            die "no stable archive of $pkg in the SDK manifests fits a $sdk_os/$sdk_arch host"
        while read -r dir url size sha1; do
            fetch "$android_base/$dir/$url" "$repo/$dir/$url" "$size"
            check_digest "$repo/$dir/$url" sha1 "$sha1" "$url"
        done < "$downloads/archives"
    done
}

# install_packages PACKAGE...: fetch and install what is not installed yet.
install_packages() {
    local installed pkg todo=
    installed=$(SDKM --list_installed 2>/dev/null | tr -d '\r' | awk 'NF { print $1 }') || installed=
    for pkg in "$@"; do
        grep -qx "$pkg" <<<"$installed" || todo="$todo$pkg"$'\n'
    done
    [ -n "$todo" ] || return 0
    get_archives $(tr '\n' ' ' <<<"$todo")
    # shellcheck disable=SC2046
    run "sdkmanager: $(tr '\n' ' ' <<<"$todo" | sed 's/ *$//')" SDKM $(tr '\n' ' ' <<<"$todo")
}

say "Android SDK packages -> $sdk"
echo "(the Android SDK licences are accepted; the details go to $log)"
( set +o pipefail; yes | SDKM --licenses > "$log" 2>&1 ) ||
    { tail -n 20 "$log" >&2; die "accepting the Android SDK licences failed"; }
install_packages platform-tools "build-tools;$build_tools" "platforms;$platform"

if [ -z "$ndk_version" ]; then
    ndk_version=$(SDKM --list 2>/dev/null | tr -d '\r' |
        awk '$1 ~ /^ndk;[0-9]+\.[0-9]+\.[0-9]+$/ { print substr($1, 5) }' |
        sort -uV | tail -n 1) || ndk_version=
fi
[ -n "$ndk_version" ] || die "cannot determine the newest stable NDK — pass --ndk <version>"
install_packages "ndk;$ndk_version"

# ---------------------------------------------------------------------------
say "Gradle -> $prefix/gradle-<version>"
# The version is the one the checked-in wrapper would download.
gradle_zip=$(tr -d '\r' < "$RADESIGN_ROOT/android/gradle/wrapper/gradle-wrapper.properties" |
    sed -n 's/^distributionUrl=.*\/\(gradle-[0-9][0-9A-Za-z.-]*\.zip\)$/\1/p')
[ -n "$gradle_zip" ] || die "cannot read the Gradle version from android/gradle/wrapper/gradle-wrapper.properties"
gradle_dir=${gradle_zip%.zip}   # gradle-8.11.1-bin.zip unpacks to gradle-8.11.1
gradle_dir=${gradle_dir%-*}
gradle_home="$prefix/$gradle_dir"
if [ ! -x "$gradle_home/bin/gradle" ]; then
    gradle_base=${RADESIGN_GRADLE_MIRROR:-https://services.gradle.org/distributions}
    gradle_base=${gradle_base%/}
    archive="$downloads/$gradle_zip"
    fetch "$gradle_base/$gradle_zip" "$archive"
    # Always from Gradle itself, mirror or not.
    gradle_sha256=
    for attempt in 1 2 3 4 5; do
        gradle_sha256=$(curl -fsSL --connect-timeout 20 \
            "https://services.gradle.org/distributions/$gradle_zip.sha256" 2>/dev/null | tr -d ' \r\n') || gradle_sha256=
        [ -n "$gradle_sha256" ] && break
        sleep 3
    done
    [ -n "$gradle_sha256" ] || die "cannot fetch the Gradle checksum from services.gradle.org (network?)"
    check_digest "$archive" sha256 "$gradle_sha256" "$gradle_base/$gradle_zip"
    mkdir -p "$downloads/gradle"
    run "unpack Gradle" unzip -q "$archive" -d "$downloads/gradle"
    [ -x "$downloads/gradle/$gradle_dir/bin/gradle" ] || die "unexpected Gradle archive layout"
    move "$downloads/gradle/$gradle_dir" "$gradle_home"
    rmdir "$downloads/gradle" 2>/dev/null || true
fi

# ---------------------------------------------------------------------------
say ".env.local.$RADESIGN_HOST"
env_file="$RADESIGN_ROOT/.env.local.$RADESIGN_HOST"
{
    echo "# Toolchain locations, written by scripts/setup-tools.sh. Not committed."
    echo "# Each value is only a default: a variable set in the environment, or in"
    echo "# .env.local, wins. These paths are for a $RADESIGN_HOST host."
    echo "export JAVA_HOME=\${JAVA_HOME:-'$(native_path "$jdk")'}"
    echo "export ANDROID_HOME=\${ANDROID_HOME:-'$(native_path "$sdk")'}"
    echo "export ANDROID_NDK_HOME=\${ANDROID_NDK_HOME:-'$(native_path "$sdk/ndk/$ndk_version")'}"
    echo "export ANDROID_USER_HOME=\${ANDROID_USER_HOME:-'$(native_path "$user_dir")'}"
    echo "export GRADLE=\${GRADLE:-'$gradle_home/bin/gradle'}"
    echo "export GRADLE_USER_HOME=\${GRADLE_USER_HOME:-'$gradle_cache'}"
    if [ -n "${RADESIGN_MAVEN_MIRROR:-}" ]; then
        echo "export RADESIGN_MAVEN_MIRROR=\${RADESIGN_MAVEN_MIRROR:-'$RADESIGN_MAVEN_MIRROR'}"
    fi
    if [ "$with_emulator" = 1 ]; then
        # The emulator looks for AVDs here, not in ANDROID_USER_HOME.
        echo "export ANDROID_AVD_HOME=\${ANDROID_AVD_HOME:-'$(native_path "$user_dir/avd")'}"
    fi
} > "$env_file"

# ---------------------------------------------------------------------------
say "Rust target aarch64-linux-android"
command -v rustup >/dev/null || die "rustup is not installed — see https://rustup.rs"
if ! rustup target list --installed | grep -qx aarch64-linux-android; then
    run "rustup target add" rustup target add aarch64-linux-android
fi

# ---------------------------------------------------------------------------
if [ "$with_emulator" = 1 ]; then
    say "Emulator and $system_image"
    install_packages emulator "$system_image"

    say "AVD $avd -> $user_dir/avd"
    if [ ! -f "$user_dir/avd/$avd.ini" ]; then
        # "no" answers the question about a custom hardware profile.
        ( set +o pipefail; echo no | AVDM create avd --name "$avd" --package "$system_image" > "$log" 2>&1 ) ||
            { tail -n 20 "$log" >&2; die "creating the AVD failed"; }
    fi
    # The screen scripts/screenshot.sh is written for.
    config="$user_dir/avd/$avd.avd/config.ini"
    [ -f "$config" ] || die "no AVD configuration at $config"
    awk -v w="$avd_width" -v h="$avd_height" -v d="$avd_density" '
        BEGIN { cw = ch = cd = 0 }
        { sub(/\r$/, "") }
        /^hw\.lcd\.width=/   { print "hw.lcd.width=" w;   cw = 1; next }
        /^hw\.lcd\.height=/  { print "hw.lcd.height=" h;  ch = 1; next }
        /^hw\.lcd\.density=/ { print "hw.lcd.density=" d; cd = 1; next }
        { print }
        END {
            if (!cw) print "hw.lcd.width=" w
            if (!ch) print "hw.lcd.height=" h
            if (!cd) print "hw.lcd.density=" d
        }' "$config" > "$config.new" && mv -- "$config.new" "$config"
fi

rm -rf "$downloads"

say "done"
cat <<EOF
Toolchain in $(native_path "$prefix")
  JDK          $JAVA_HOME
  Gradle       $gradle_home/bin/gradle
  Android SDK  $ANDROID_HOME
  NDK          $sdk/ndk/$ndk_version
  Rust target  aarch64-linux-android
EOF
[ "$with_emulator" = 1 ] && echo "  emulator     AVD '$avd', ${avd_width}x${avd_height} at ${avd_density} dpi"
cat <<EOF
The other scripts take these from $env_file
Next:
  scripts/build-bindings.sh   Kotlin bindings and the Rust library for Android
  scripts/build-app.sh        debug APK
EOF
[ "$with_emulator" = 1 ] && echo "  scripts/run-emulator.sh && scripts/screenshot.sh"
