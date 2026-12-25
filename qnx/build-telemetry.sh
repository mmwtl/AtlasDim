#!/bin/sh
set -eu

qnx_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
source_dir="$qnx_dir/src"
output="$qnx_dir/atlasdim-telemetry"

if command -v qcc >/dev/null 2>&1; then
    qcc -Vgcc_ntoaarch64le -std=gnu11 -O2 -Wall -Wextra -Werror -s \
        "$source_dir/telemetry.c" -o "$output"
    exit
fi

# An NDK LLVM install is enough for the C client. The head unit supplies libc at runtime.
llvm_bin=${ATLAS_QNX_LLVM_BIN:-}
if [ -z "$llvm_bin" ]; then
    for candidate in "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"/ndk/*/toolchains/llvm/prebuilt/*/bin; do
        if [ -x "$candidate/clang" ] && [ -x "$candidate/ld.lld" ]; then
            llvm_bin="$candidate"
        fi
    done
fi
if [ -z "$llvm_bin" ]; then
    printf '%s\n' 'QNX qcc or an LLVM bin directory (ATLAS_QNX_LLVM_BIN) is required.' >&2
    exit 1
fi

build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT
target=aarch64-none-elf

# Define the QNX libc import symbols for the linker. The import object is never shipped.
for symbol in _init_libc __get_errno_ptr exit _exit dlopen dlsym poll clock_gettime alarm \
        read write getpid snprintf memcmp memcpy memset strlen strcpy; do
    printf '.global %s\n.type %s, %%function\n%s: ret\n' "$symbol" "$symbol" "$symbol"
done > "$build_dir/imports.s"
"$llvm_bin/clang" --target="$target" -c "$build_dir/imports.s" -o "$build_dir/imports.o"
"$llvm_bin/ld.lld" -shared -soname libc.so.4 "$build_dir/imports.o" -o "$build_dir/libc.so.4"

"$llvm_bin/clang" --target="$target" -DATLAS_QNX_CROSS -std=gnu11 -O2 \
    -Wall -Wextra -Werror -ffreestanding -fPIE -fno-stack-protector -mno-outline-atomics \
    -c "$source_dir/telemetry.c" -o "$build_dir/telemetry.o"
"$llvm_bin/clang" --target="$target" -c "$source_dir/qnx_start.s" -o "$build_dir/start.o"
"$llvm_bin/ld.lld" -pie -e _start --no-rosegment --hash-style=gnu --build-id=sha1 \
    -z max-page-size=65536 -z norelro -z now --strip-all \
    --dynamic-linker /usr/lib/ldqnx-64.so.2 \
    "$build_dir/start.o" "$build_dir/telemetry.o" "$build_dir/libc.so.4" -o "$output"
