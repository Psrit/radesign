# Shared by the scripts in this directory. Source it; never run it.
#
# Tool locations come from the standard environment variables (JAVA_HOME,
# ANDROID_HOME, ANDROID_NDK_HOME, ...). Two optional files in the repository
# root, both git-ignored, supply what the environment does not set:
#   .env.local          yours, to write by hand
#   .env.local.<host>   written by scripts/setup-tools.sh for this host

RADESIGN_ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"

case "$(uname -s)" in
    MINGW*|MSYS*|CYGWIN*) RADESIGN_HOST=windows ;;   # Git Bash and friends
    Darwin*)              RADESIGN_HOST=macos ;;
    Linux*)               RADESIGN_HOST=linux ;;
    *) echo "error: unsupported host: $(uname -s)" >&2; exit 1 ;;
esac

case "$RADESIGN_HOST" in windows) RADESIGN_EXE=.exe ;; *) RADESIGN_EXE= ;; esac

for radesign_env in "$RADESIGN_ROOT/.env.local" "$RADESIGN_ROOT/.env.local.$RADESIGN_HOST"; do
    if [ -f "$radesign_env" ]; then
        # shellcheck source=/dev/null
        . "$radesign_env"
    fi
done

radesign_die() { echo "error: $*" >&2; exit 1; }

# radesign_require VAR "what it is needed for": exit with a hint when unset.
radesign_require() {
    eval "value=\${$1:-}"
    [ -n "$value" ] || radesign_die "$1 is not set ($2). Export it, or run scripts/setup-tools.sh"
}

# radesign_gradle ARGS...: run Gradle through the checked-in wrapper, or the
# executable named by $GRADLE when the machine has an installation. With
# RADESIGN_MAVEN_MIRROR set, Google Maven and Maven Central are read from
# that mirror (see gradle-mirror.gradle next to this file).
radesign_gradle() {
    radesign_init=()
    if [ -n "${RADESIGN_MAVEN_MIRROR:-}" ]; then
        radesign_init=(--init-script "$RADESIGN_ROOT/scripts/gradle-mirror.gradle")
    fi
    if [ -n "${GRADLE:-}" ]; then
        "$GRADLE" -p "$RADESIGN_ROOT/android" ${radesign_init[@]+"${radesign_init[@]}"} "$@"
    else
        (cd "$RADESIGN_ROOT/android" && ./gradlew ${radesign_init[@]+"${radesign_init[@]}"} "$@")
    fi
}
