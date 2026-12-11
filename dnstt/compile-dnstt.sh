#!/bin/bash
# Build the Lara DNSTT DNS-tunnel client (Go) into an Android .aar via gomobile.
#
# Produces V2rayNG/app/libs/dnstt.aar (arm64 by default) which is loaded by
# net.ragiljarvis.lara.service.DnsttBridgeManager through the gomobile bindings.
#
# Requirements: Go (with gomobile + gobind in PATH), Android NDK ($NDK_HOME).
#   go install golang.org/x/mobile/cmd/gomobile@latest
#   go install golang.org/x/mobile/cmd/gobind@latest
#   gomobile init
set -o errexit
set -o pipefail
set -o nounset

__dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if [[ -z "${NDK_HOME:-}" || ! -d "${NDK_HOME:-}" ]]; then
  echo "Android NDK: NDK_HOME not found. please set env \$NDK_HOME"
  exit 1
fi
# gomobile looks up the SDK itself; point it at the project SDK layout.
export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/android-sdk}"
export ANDROID_HOME="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
if [[ ! -d "$ANDROID_SDK_ROOT" ]]; then
  echo "Android SDK not found at \$ANDROID_SDK_ROOT=$ANDROID_SDK_ROOT"
  exit 1
fi

TARGET="${DNSTT_TARGET:-android/arm64}"   # default arm64-only (project policy)
OUT_AAR="${__dir}/../V2rayNG/app/libs/dnstt.aar"

mkdir -p "$(dirname "$OUT_AAR")"

# Build in place (go.mod's tool directive must be present here). -trimpath keeps
# local filesystem paths out of the binary; -ldflags="-s -w" strips debug info.
gomobile bind \
  -trimpath \
  -ldflags="-s -w" \
  -androidapi 21 \
  -target="$TARGET" \
  -o "$OUT_AAR" \
  ./mobile

echo "DNSTT .aar built: $OUT_AAR"
