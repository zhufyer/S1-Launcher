#!/bin/sh
# Pulls the prebuilt binaries this fork reuses unchanged from Winlator 11.3 (LGPL-2.1):
#   app/src/main/assets/*  (rootfs, box64, dxvk, turnip, vortek, wine components …)
#   app/src/main/jniLibs/arm64-v8a/*.so
set -e
cd "$(dirname "$0")"
APK=/tmp/Winlator_11.3.apk
[ -f $APK ] || curl -L -o $APK https://github.com/brunodev85/winlator/releases/download/v11.3.0/Winlator_11.3.apk
rm -rf /tmp/wl && mkdir -p /tmp/wl && unzip -q $APK 'assets/*' 'lib/arm64-v8a/*' -d /tmp/wl
mkdir -p app/src/main/assets app/src/main/jniLibs/arm64-v8a
cp -rn /tmp/wl/assets/* app/src/main/assets/
cp /tmp/wl/lib/arm64-v8a/*.so app/src/main/jniLibs/arm64-v8a/
echo "binaries in place"
# Re-target hard-coded /data/data/com.winlator paths to this app's package (same length)
pip install -q zstandard >/dev/null 2>&1 || true
python3 tools-repackage.py app/src/main
