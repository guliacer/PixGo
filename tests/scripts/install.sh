#!/bin/bash
# tests/scripts/install.sh
# 安装 PixGo APK 到设备，附带清理旧版本。
# 用法: ./tests/scripts/install.sh [apk-path]

set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib.sh"

lib_require_adb
SERIAL=$(lib_device_serial)
APK=${1:-app/build/outputs/apk/debug/app-debug.apk}

if [ ! -f "$APK" ]; then
    echo "❌ APK 不存在: $APK" >&2
    exit 1
fi

echo "📦 安装 $APK 到 $SERIAL"
"$ADB" -s "$SERIAL" install -r -t "$APK"
echo "✅ 安装完成"
