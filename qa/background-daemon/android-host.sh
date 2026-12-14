#!/bin/sh
# Run after installing the debug APK and its instrumentation APK on the emulator.
set -eu
cd "$(dirname "$0")/../.."
serial=${1:?pass emulator serial}
tmp=$(mktemp -d)
cleanup() {
    if [ -n "${pid:-}" ]; then
        kill "$pid" 2>/dev/null || true
        wait "$pid" 2>/dev/null || true
    fi
    rm -rf "$tmp"
}
trap cleanup EXIT
cc -DATLAS_HOST_TEST -Wall -Wextra -Werror -O2 -fsanitize=address,undefined \
    qnx/src/background.c qa/background-daemon/screen_mock.c -lm -o "$tmp/server"
UBSAN_OPTIONS=halt_on_error=1 "$tmp/server" 2 0 127 0 0 1 > "$tmp/frames" 2> "$tmp/log" &
pid=$!
adb -s "$serial" shell am instrument -w -e hostBackground true \
    com.mmwtl.atlasdim.test/com.mmwtl.atlasdim.SceneTestRunner | tee "$tmp/result"
cat "$tmp/log"
grep -q 'PASS Android to native' "$tmp/result"
kill -0 "$pid"
test "$(grep -c 'effects applied' "$tmp/log")" -eq 2
test "$(grep -c '^BASE' "$tmp/frames")" -eq 2
test "$(grep -c '^CLOSE' "$tmp/frames")" -eq 1
awk '/^POST/ { unique[$2]=1; n++ } END {
    for (x in unique) count++
    print n, "posts,", count, "distinct frames"
    if (count < 10) exit 1
}' "$tmp/frames"
