#!/usr/bin/env bash
# Builds the resvg C API as one shared library and lays it out as a bundle the
# vector provider can deploy from.
#
# The provider binds twelve C functions of resvg through java.lang.foreign, so what
# ships is the cdylib of the `resvg-capi` crate and nothing else: resvg is pure Rust
# and links no library of its own beyond the system C runtime.
#
# Usage: tools/build-resvg.sh <output directory>
#
#   RESVG_VERSION   the upstream tag to build, without the leading v (default below)
#   RESVG_SHA256    what the source archive must hash to, so the bytes are pinned
#                   rather than the tag, which upstream may move
#   PLATFORM        the token the bundle is keyed by (linux-x64, linux-arm64,
#                   windows-x64, windows-arm64, macos-arm64). Derived from the
#                   host when unset.
#   CARGO_TARGET    a Rust target triple to cross build for, optional
#   RESVG_WORK      where the source is unpacked and built (default: a temp dir)
#
# The output directory ends up flat: the library, the two licence texts the terms
# require us to carry, and index.txt, whose first line is the bundle's fingerprint
# and whose remaining lines name its files. A jar cannot enumerate its own
# resources, which is what the index is for.
set -euo pipefail

OUT="${1:?usage: build-resvg.sh <output directory>}"
RESVG_VERSION="${RESVG_VERSION:-0.51.0}"
RESVG_SHA256="${RESVG_SHA256:-ea1217acbbc07a5260ebf824503cb75d4080493485235cbe67f97e7921b076ba}"

# The host, in the vocabulary the launcher already names its own builds with
# (build_release.yml --platform), which is also what the loader derives at run time.
if [ -z "${PLATFORM:-}" ]; then
    case "$(uname -s)" in
        Linux)  os=linux ;;
        Darwin) os=macos ;;
        MINGW*|MSYS*|CYGWIN*) os=windows ;;
        *) echo "build-resvg: unknown host $(uname -s), name PLATFORM yourself" >&2; exit 1 ;;
    esac
    case "$(uname -m)" in
        x86_64|amd64) arch=x64 ;;
        arm64|aarch64) arch=arm64 ;;
        *) echo "build-resvg: unknown host $(uname -m), name PLATFORM yourself" >&2; exit 1 ;;
    esac
    PLATFORM="$os-$arch"
fi

case "$PLATFORM" in
    windows-*) LIBRARY=resvg.dll ;;
    macos-*)   LIBRARY=libresvg.dylib ;;
    linux-*)   LIBRARY=libresvg.so ;;
    *) echo "build-resvg: no library name for $PLATFORM" >&2; exit 1 ;;
esac

# macOS ships shasum and no sha256sum, and the Windows runners have whichever of
# the two their bash environment brought.
sha256_of() {
    if command -v sha256sum > /dev/null 2>&1; then
        sha256sum "$1" | cut -d' ' -f1
    else
        shasum -a 256 "$1" | cut -d' ' -f1
    fi
}

WORK="${RESVG_WORK:-$(mktemp -d)}"
mkdir -p "$WORK"
SRC="$WORK/resvg-$RESVG_VERSION"
ARCHIVE="$WORK/resvg-v$RESVG_VERSION.tar.gz"

echo "build-resvg: $PLATFORM, resvg $RESVG_VERSION, into $OUT"

if [ ! -d "$SRC" ]; then
    if [ ! -f "$ARCHIVE" ]; then
        curl -sSL --fail -o "$ARCHIVE" \
            "https://github.com/linebender/resvg/archive/v$RESVG_VERSION/resvg-v$RESVG_VERSION.tar.gz"
    fi
    # The tag is upstream's to move and a generated archive is not signed, so the
    # bytes are what is pinned here. A mismatch is a different source tree, whatever
    # the tag says, and it stops the build rather than reaching a shipped binary.
    actual="$(sha256_of "$ARCHIVE")"
    if [ "$actual" != "$RESVG_SHA256" ]; then
        echo "build-resvg: the source archive is not the one this revision pins." >&2
        echo "  expected: $RESVG_SHA256" >&2
        echo "  got:      $actual" >&2
        exit 1
    fi
    tar -xzf "$ARCHIVE" -C "$WORK"
fi

cd "$SRC"

# --locked: the workspace ships its own Cargo.lock, so the dependency tree is the
# one upstream released rather than whatever resolves today.
build=(cargo build --release --locked -p resvg-capi)
target_dir="target/release"
if [ -n "${CARGO_TARGET:-}" ]; then
    build+=(--target "$CARGO_TARGET")
    target_dir="target/$CARGO_TARGET/release"
fi

# A cdylib on MSVC links the Visual C++ runtime dynamically, which a person's machine
# carries only if some other program installed it. Static is the whole redistributable
# question answered, and resvg has no C dependency that would object to it.
if [ "${PLATFORM#windows-}" != "$PLATFORM" ]; then
    export RUSTFLAGS="${RUSTFLAGS:-} -C target-feature=+crt-static"
fi

"${build[@]}"

mkdir -p "$OUT"
cp "$target_dir/$LIBRARY" "$OUT/$LIBRARY"

# Four megabytes of it is debug information nobody reads from a shipped launcher.
# MSVC keeps symbols in a pdb beside the dll rather than inside it, so there is
# nothing to strip there and the tool does not exist either.
case "$PLATFORM" in
    linux-*) strip --strip-unneeded "$OUT/$LIBRARY" ;;
    macos-*) strip -x "$OUT/$LIBRARY" ;;
esac

# Apache-2.0 or MIT, and both texts travel with the binary.
cp LICENSE-APACHE "$OUT/LICENSE-APACHE"
cp LICENSE-MIT "$OUT/LICENSE-MIT"

# The fingerprint names the version and the exact binary, so a cache directory is
# never reused across a rebuild, and two bundles of the same bytes share one.
digest="$(sha256_of "$OUT/$LIBRARY")"
{
    echo "$RESVG_VERSION-${digest:0:16}"
    echo "$LIBRARY"
    echo "LICENSE-APACHE"
    echo "LICENSE-MIT"
} > "$OUT/index.txt"

echo "build-resvg: $(du -h "$OUT/$LIBRARY" | cut -f1) $LIBRARY, fingerprint $RESVG_VERSION-${digest:0:16}"
