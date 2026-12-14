#!/bin/sh
set -eu
cd "$(dirname "$0")"
if command -v qcc >/dev/null 2>&1; then
    qcc -Vgcc_ntoaarch64le -std=gnu11 -O2 -Wall -Wextra -Werror -s \
        src/background.c -lscreen -lsocket -o atlasdim-background
    exit
fi
# Same freestanding QNX 7 AArch64 entry point as build-telemetry.sh.
bin=${ATLAS_QNX_LLVM_BIN:-}
if [ -z "$bin" ]; then
    for dir in "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"/ndk/*/toolchains/llvm/prebuilt/*/bin; do
        if [ -x "$dir/ld.lld" ]; then bin=$dir; fi
    done
fi
[ -n "$bin" ] || { echo "Set ANDROID_HOME or ATLAS_QNX_LLVM_BIN" >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
compile() { "$bin/clang" --target=aarch64-none-elf -c "$@"; }
# Import stubs only supply SONAMEs and symbols at link time.
imports() {
    name=$1
    shift
    for symbol in "$@"; do
        printf '.global %s\n.type %s, %%function\n%s: ret\n' "$symbol" "$symbol" "$symbol"
    done > "$tmp/imports.s"
    compile "$tmp/imports.s" -o "$tmp/imports.o"
    "$bin/ld.lld" -shared -soname "$name" "$tmp/imports.o" -o "$tmp/$name"
}
imports libc.so.4 _init_libc __get_errno_ptr exit _exit poll clock_gettime alarm read write \
    close signal memcmp memcpy memset strlen
imports libsocket.so.3 socket bind listen accept setsockopt
imports libscreen.so.1 $(sed -n 's/^int \(screen_[a-z_]*\)(.*/\1/p' src/background_screen.h)
compile -DATLAS_QNX_CROSS -std=gnu11 -O2 -Wall -Wextra -Werror -ffreestanding -fPIE \
    -fno-stack-protector -fno-math-errno src/background.c -o "$tmp/background.o"
compile src/qnx_start.s -o "$tmp/start.o"
"$bin/ld.lld" -pie -e _start --no-rosegment --hash-style=gnu --build-id=sha1 \
    -z max-page-size=65536 -z norelro -z now --strip-all \
    --dynamic-linker /usr/lib/ldqnx-64.so.2 "$tmp/start.o" "$tmp/background.o" \
    "$tmp/libscreen.so.1" "$tmp/libsocket.so.3" "$tmp/libc.so.4" -o atlasdim-background
