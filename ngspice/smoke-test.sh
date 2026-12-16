#!/usr/bin/env bash
# Checks an ngspice-dist/<platform> folder by running it the way CircuitSim
# does (NgSpiceBundle): copied into a folder whose path has a space, with a
# generated spinit, on a POLY source that needs the XSPICE code models.
#
#   ngspice/smoke-test.sh <platform> <dist-dir>
set -euo pipefail

PLATFORM="${1:?usage: $0 <platform> <dist-dir>}"
DIST="${2:?usage: $0 <platform> <dist-dir>}"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

case "$PLATFORM" in
  windows-*)
    # ASCII only: the mod never puts the Windows build anywhere else.
    ROOT="$WORK/game dir/circuitsim/ngspice/$PLATFORM"
    EXE="$ROOT/bin/ngspice_con.exe" ;;
  *)
    ROOT="$WORK/game dir é/circuitsim/ngspice/$PLATFORM"
    EXE="$ROOT/bin/ngspice" ;;
esac
mkdir -p "$ROOT"
cp -R "$DIST/." "$ROOT/"
chmod +x "$EXE"

mkdir -p "$ROOT/share/ngspice/scripts"
{
  echo 'alias exit quit'
  echo 'unset osdi_enabled'
  echo 'if $?xspice_enabled'
  for cm in "$ROOT"/lib/ngspice/*.cm; do
    case "$PLATFORM" in
      windows-*) echo " codemodel ../lib/ngspice/$(basename "$cm")" ;;
      *)         echo " codemodel '$cm'" ;;
    esac
  done
  echo 'end'
} > "$ROOT/share/ngspice/scripts/spinit"

printf 'poly\nV1 1 0 2\nE1 2 0 POLY(1) 1 0 0 3\nR1 2 0 1k\n.control\nop\nprint v(2)\n.endc\n.end\n' \
  > "$WORK/poly.cir"
cd "$WORK"
case "$PLATFORM" in
  windows-*)
    out="$(env -u SPICE_LIB_DIR -u SPICE_SCRIPTS "$EXE" -b poly.cir 2>&1 || true)" ;;
  *)
    out="$(SPICE_LIB_DIR="$ROOT/share/ngspice" SPICE_SCRIPTS="$ROOT/share/ngspice/scripts" \
      "$EXE" -b poly.cir 2>&1 || true)" ;;
esac
printf '%s\n' "$out" | tr -d '\r' | grep -v '^\s*$' | tail -n 6
if ! printf '%s\n' "$out" | tr -d '\r' | grep -q 'v(2) = 6.000000e+00'; then
  echo "smoke test failed for $PLATFORM" >&2
  exit 1
fi
echo "smoke test passed for $PLATFORM"
