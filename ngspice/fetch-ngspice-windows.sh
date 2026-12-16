#!/usr/bin/env bash
# Puts the official Windows build of ngspice into the layout CircuitSim bundles.
#
#   ngspice/fetch-ngspice-windows.sh <output-dir>
#
# output-dir is usually ngspice-dist/windows-x86_64 in the repository root.
# Needs curl and 7z. The official package is built with MSVC and a static C
# runtime: ngspice_con.exe only needs Windows system DLLs plus the three DLLs
# copied next to it here (LLVM OpenMP, libsndfile, libsamplerate), and those
# three only need KERNEL32.
#
# Environment overrides:
#   NGSPICE_VERSION       default 47
#   NGSPICE_WIN_SHA256    checksum of ngspice-${NGSPICE_VERSION}_64.7z
#   NGSPICE_WIN_ARCHIVE   use this local archive instead of downloading it
set -euo pipefail

OUT="${1:?usage: $0 <output-dir>}"
VERSION="${NGSPICE_VERSION:-47}"
SHA256="${NGSPICE_WIN_SHA256:-59225971bd68cdd1199443649aa4615a9e6d684933f205ab49006a3942518f5a}"
CODEMODELS="spice2poly analog digital xtradev xtraevt table tlines"
BINARIES="ngspice_con.exe libomp140.x86_64.dll samplerate.dll sndfile.dll"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

ARCHIVE="${NGSPICE_WIN_ARCHIVE:-}"
if [ -z "$ARCHIVE" ]; then
  ARCHIVE="$WORK/ngspice-${VERSION}_64.7z"
  curl -fsSL --retry 3 -o "$ARCHIVE" \
    "https://sourceforge.net/projects/ngspice/files/ng-spice-rework/$VERSION/ngspice-${VERSION}_64.7z/download"
fi
ACTUAL="$(sha256sum "$ARCHIVE" | cut -d' ' -f1)"
if [ "$ACTUAL" != "$SHA256" ]; then
  echo "checksum mismatch for $ARCHIVE: got $ACTUAL, expected $SHA256" >&2
  exit 1
fi

# Under Git Bash on Windows, 7z.exe needs Windows paths: MSYS would leave the
# -o argument alone, and 7z would read /tmp as C:\tmp.
native() { if command -v cygpath > /dev/null; then cygpath -w "$1"; else printf '%s' "$1"; fi; }
7z x -y -bso0 -bsp0 -o"$(native "$WORK/x")" "$(native "$ARCHIVE")" \
  'Spice64/bin/*' 'Spice64/lib/ngspice/*.cm' 'Spice64/docs/COPYING'
SRC="$WORK/x/Spice64"

rm -rf "$OUT"
mkdir -p "$OUT/bin" "$OUT/lib/ngspice"
for f in $BINARIES; do cp "$SRC/bin/$f" "$OUT/bin/$f"; done
for cm in $CODEMODELS; do cp "$SRC/lib/ngspice/$cm.cm" "$OUT/lib/ngspice/$cm.cm"; done
cp "$SRC/docs/COPYING" "$OUT/COPYING"

# The DLLs aren't ngspice's own code, so name them and their licenses.
ver() { grep -aoE "$2[0-9]+\.[0-9]+\.[0-9]+" "$OUT/bin/$1" | head -n1 | sed "s/^$2//"; }
SNDFILE_VER="$(ver sndfile.dll 'libsndfile-')"
SAMPLERATE_VER="$(ver samplerate.dll 'libsamplerate-')"
cat > "$OUT/THIRD-PARTY.txt" <<EOF
ngspice $VERSION for Windows, from the official package ngspice-${VERSION}_64.7z:
https://sourceforge.net/projects/ngspice/files/ng-spice-rework/$VERSION/
ngspice is under the Modified BSD license, with the exceptions listed in
COPYING, which also has the full license texts.

The DLLs next to ngspice_con.exe come from the same package, unchanged:

sndfile.dll           libsndfile ${SNDFILE_VER:-(version unknown)}, GNU LGPL 2.1 or later
                      (license text in COPYING). Source:
                      https://github.com/libsndfile/libsndfile
samplerate.dll        libsamplerate ${SAMPLERATE_VER:-(version unknown)}, BSD 2-clause license.
                      Source: https://github.com/libsndfile/libsamplerate
libomp140.x86_64.dll  LLVM OpenMP runtime, as Microsoft redistributes it with
                      Visual C++. Upstream: https://github.com/llvm/llvm-project
                      (Apache 2.0 with LLVM exception)
EOF

echo "ngspice $VERSION for windows-x86_64 written to $OUT"
