#!/usr/bin/env bash
# Builds the self-contained ngspice that CircuitSim bundles for Linux or macOS.
#
#   ngspice/build-ngspice-unix.sh <platform> <output-dir>
#
#   platform:   linux-x86_64 | linux-aarch64 | macos-aarch64 | macos-x86_64
#   output-dir: usually ngspice-dist/<platform> in the repository root
#
# The result is bin/ngspice plus the seven XSPICE code models in lib/ngspice/.
# It is built without X11, readline and FFTW (ngspice falls back to its own
# FFT), so at run time it needs only the C library, libstdc++ and libgcc_s.
# Build Linux binaries on an old distribution (CI uses AlmaLinux 8) so they
# run on every newer one: built there, ngspice 47 needs glibc 2.17 and nothing
# newer than GLIBCXX_3.4.14 from libstdc++ (GCC 4.5, 2010).
#
# Environment overrides:
#   NGSPICE_VERSION   default 47
#   NGSPICE_SHA256    checksum of ngspice-$NGSPICE_VERSION.tar.gz
#   NGSPICE_TARBALL   use this local tarball instead of downloading it
#   JOBS              parallel make jobs (default: number of CPUs)
set -euo pipefail

PLATFORM="${1:?usage: $0 <platform> <output-dir>}"
OUT="${2:?usage: $0 <platform> <output-dir>}"
# The build runs in a temporary folder: a relative output folder must be made
# absolute now, or the result lands in that folder and is deleted with it.
case "$OUT" in
  /*) ;;
  *) OUT="$PWD/$OUT" ;;
esac
VERSION="${NGSPICE_VERSION:-47}"
SHA256="${NGSPICE_SHA256:-894e649651f1838a14095e5a5439e7d3aa63e87ede14d283173fda4fcdef675f}"
CODEMODELS="spice2poly analog digital xtradev xtraevt table tlines"

case "$PLATFORM" in
  linux-*) OS=linux ;;
  macos-*) OS=macos ;;
  *) echo "unknown platform: $PLATFORM" >&2; exit 2 ;;
esac

if [ "$OS" = macos ]; then
  JOBS="${JOBS:-$(sysctl -n hw.ncpu)}"
  sha256() { shasum -a 256 "$1" | cut -d' ' -f1; }
  # Without this the binaries only run on the build machine's macOS version
  # or newer. 11.0 is the first release for Apple Silicon.
  case "$PLATFORM" in
    macos-aarch64) export MACOSX_DEPLOYMENT_TARGET="${MACOSX_DEPLOYMENT_TARGET:-11.0}" ;;
    *)             export MACOSX_DEPLOYMENT_TARGET="${MACOSX_DEPLOYMENT_TARGET:-10.15}" ;;
  esac
else
  JOBS="${JOBS:-$(nproc)}"
  sha256() { sha256sum "$1" | cut -d' ' -f1; }
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

TARBALL="${NGSPICE_TARBALL:-}"
if [ -z "$TARBALL" ]; then
  TARBALL="$WORK/ngspice-$VERSION.tar.gz"
  curl -fsSL --retry 3 -o "$TARBALL" \
    "https://sourceforge.net/projects/ngspice/files/ng-spice-rework/$VERSION/ngspice-$VERSION.tar.gz/download"
fi
ACTUAL="$(sha256 "$TARBALL")"
if [ "$ACTUAL" != "$SHA256" ]; then
  echo "checksum mismatch for $TARBALL: got $ACTUAL, expected $SHA256" >&2
  exit 1
fi

tar xzf "$TARBALL" -C "$WORK"
mkdir "$WORK/build"
cd "$WORK/build"

# Their output, thousands of compiler warnings included, goes to log files;
# when a step fails, its errors and the end of its log are shown.
if ! "$WORK/ngspice-$VERSION/configure" \
  --prefix=/opt/ngspice \
  --disable-debug \
  --enable-xspice \
  --disable-openmp \
  --with-x=no \
  --with-readline=no \
  --with-fftw3=no \
  > configure.log 2>&1; then
  echo "configure failed. The end of its output, then of config.log:" >&2
  tail -n 30 configure.log >&2
  tail -n 60 config.log >&2 || true
  exit 1
fi

if ! make -j"$JOBS" > make.log 2>&1; then
  echo "make failed. Its first errors, then the end of its output:" >&2
  grep -E -m 30 'error|Error' make.log >&2 || true
  tail -n 40 make.log >&2
  exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT/bin" "$OUT/lib/ngspice"
cp src/ngspice "$OUT/bin/ngspice"
for cm in $CODEMODELS; do
  cp "src/xspice/icm/$cm/$cm.cm" "$OUT/lib/ngspice/$cm.cm"
done
cp "$WORK/ngspice-$VERSION/COPYING" "$OUT/COPYING"
cat > "$OUT/SOURCE.txt" <<EOF
ngspice $VERSION for $PLATFORM, built without changes from
https://sourceforge.net/projects/ngspice/files/ng-spice-rework/$VERSION/ngspice-$VERSION.tar.gz
(SHA-256 $SHA256) by ngspice/build-ngspice-unix.sh in the CircuitSim
repository. Licenses: see COPYING.
EOF

if [ "$OS" = macos ]; then
  strip -x "$OUT/bin/ngspice" "$OUT"/lib/ngspice/*.cm
  # Stripping invalidates the linker's ad-hoc signature, and Apple Silicon
  # refuses to run unsigned code, so sign again (ad hoc).
  codesign --force --sign - "$OUT/bin/ngspice" "$OUT"/lib/ngspice/*.cm
else
  strip "$OUT/bin/ngspice" "$OUT"/lib/ngspice/*.cm
fi

# Refuse a build that links anything players won't have, such as a Homebrew
# library or a readline the configure step picked up anyway.
bad=""
for f in "$OUT/bin/ngspice" "$OUT"/lib/ngspice/*.cm; do
  if [ "$OS" = macos ]; then
    deps="$(otool -L "$f" | tail -n +2 | awk '{print $1}')"
    for d in $deps; do
      case "$d" in
        /usr/lib/*|/System/*) ;;
        *) bad="$bad $(basename "$f"):$d" ;;
      esac
    done
  else
    deps="$(readelf -d "$f" | sed -n 's/.*Shared library: \[\(.*\)\]/\1/p')"
    for d in $deps; do
      case "$d" in
        libc.so.*|libm.so.*|libdl.so.*|libpthread.so.*|librt.so.*|libstdc++.so.*|libgcc_s.so.*|ld-linux*) ;;
        *) bad="$bad $(basename "$f"):$d" ;;
      esac
    done
  fi
done
if [ -n "$bad" ]; then
  echo "unexpected shared libraries:$bad" >&2
  exit 1
fi

echo "ngspice $VERSION for $PLATFORM written to $OUT"
