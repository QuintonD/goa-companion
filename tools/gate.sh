#!/usr/bin/env bash
# The Gradle checks of the ship-check skill, each in a Gradle and Kotlin daemon of its own.
#   tools/gate.sh                          every step below
#   tools/gate.sh "lintDebug" "detekt ktlintCheck"   only these steps (one argument is one build)
#
# Neither one build of it all nor one step after the other on the same daemon fits oldboi's memory: the daemon keeps
# what the step before used (2.9 GB after a release build) while the next one starts its test JVMs. Each was killed
# twice (2026-11-28 and 2026-12-02), and what had run was run again. Stopping the daemons gives the memory back.
# Every step runs, also after one fails; the exit code is 1 when any failed.
set -uo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root" || exit 1

steps=("$@")
if ((${#steps[@]} == 0)); then
    steps=(
        "assembleDebug"
        "testDebugUnitTest"
        ":core:model:allTests :core:domain:allTests :core:game:allTests :tools:catalog-import:test"
        "lintDebug"
        "detekt ktlintCheck"
        "verifyRoborazziDebug"
    )
fi

# goa-gradle where there is one (oldboi's memory cap, ADR-038), in this checkout and not in ~/goa-companion.
build() {
    if command -v goa-gradle >/dev/null; then
        GOA_DIR="$root" goa-gradle "$@"
    else
        ./gradlew "$@"
    fi
}

# --stop ends every Gradle daemon of this version on the machine, so never while someone else's build runs on one.
stop_daemons() {
    if pgrep -f '^[^ ]*java .*gradle-wrapper\.jar' >/dev/null 2>&1; then
        echo "gate: another Gradle build is running on this machine; one at a time (ADR-038). Try again after it." >&2
        return 1
    fi
    build --stop >/dev/null 2>&1
}

logs="$root/build/gate"
mkdir -p "$logs"
failed=0
results=()
trap 'stop_daemons || true' EXIT

n=0
for step in "${steps[@]}"; do
    n=$((n + 1))
    log="$logs/$n.log"
    started=$SECONDS
    echo "==> $step (log: $log)"
    # Before the step too: a daemon an earlier build left behind takes the same memory.
    stop_daemons || exit 75
    # One argument is one build, so its words are the tasks. With --continue one failure doesn't hide the next.
    # shellcheck disable=SC2086
    if build --continue $step >"$log" 2>&1; then
        verdict=pass
    else
        verdict=FAIL
        failed=1
        grep -E "FAILED|What went wrong|disappeared" -A3 "$log" | head -40
    fi
    results+=("$verdict  $((SECONDS - started)) s  $step")
done

echo
printf '%s\n' "${results[@]}"
exit "$failed"
