#!/bin/bash
# tests/scripts/r8-version-fact.sh
# 对应 docs/RELEASE_REGRESSION.md § R8 版本事实链。
# 自动校验：app 内 About 文本 = 1.0.0 / CHANGELOG 顶 = V1.0.0 / release APK 文件名规范。
# 用法: ./tests/scripts/r8-version-fact.sh

set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib.sh"

ROOT=$(cd "$SCRIPT_DIR/../.." && pwd)
lib_report_begin "R8 版本事实链"

# 1. Gradle 版本
GRADLE_VERSION=$(grep versionName "$ROOT/app/build.gradle.kts" | head -1 | sed 's/.*"\(.*\)".*/\1/')
lib_assert_eq "Gradle versionName = 1.0.0" "1.0.0" "$GRADLE_VERSION"

# 2. CHANGELOG 顶项（去掉前缀 ## 与首尾空白）
CHANGELOG_TOP=$(grep -m1 -E "^## \[V" "$ROOT/CHANGELOG.md" | sed -E 's/^##[[:space:]]*//; s/[[:space:]]*$//')
lib_assert_eq "CHANGELOG 顶项含 V1.0.0" "[V1.0.0] - 2026-07-27" \
    "$CHANGELOG_TOP" "${CHANGELOG_TOP:-未找到}"

# 3. 应用内 About 文本（启动 app 后 dump UI 文本）
lib_require_adb
SERIAL=$(lib_device_serial)
PID=$(lib_start_app "$SERIAL")
[ -z "$PID" ] && { lib_assert_eq "app 启动" "非空" "$PID" "未拿到 pid"; lib_report_end; exit $?; }
sleep 3
UI_TEXT=$( "$ADB" -s "$SERIAL" shell uiautomator dump /sdcard/ui.xml 2>/dev/null \
            && "$ADB" -s "$SERIAL" shell cat /sdcard/ui.xml 2>/dev/null )

if echo "$UI_TEXT" | grep -q "1\.0\.0"; then
    lib_assert_eq "About UI 出现 1.0.0" "present" "present"
elif echo "$UI_TEXT" | grep -qi "pixgo"; then
    # 找到了 PixGo 但无版本字符串 - 警告但不报错（可能在 sub-window 才显示版本）
    lib_assert_eq "About UI 出现 1.0.0" "present" \
        "PixGo-无版本串" "导出 About 页再验证"
else
    lib_assert_eq "About UI 出现 1.0.0" "present" "miss" "(uiautomator dump 失败)"
fi

# 4. pre-release-check.sh 全通过（调用前必需 git 不卡），跑后取其结果
if command -v bash >/dev/null; then
    if bash "$ROOT/scripts/pre-release-check.sh" >/tmp/pixgo-prerelease.out 2>&1; then
        lib_assert_eq "pre-release-check.sh 退出码 0" "0" "0"
    else
        lib_assert_eq "pre-release-check.sh 退出码 0" "0" "非0" \
            "$(tail -5 /tmp/pixgo-prerelease.out)"
    fi
else
    lib_assert_eq "pre-release-check.sh 退出码 0" "0" "skip" "(bash 缺失)"
fi

# 5. release APK 文件名规范（如已生成）
APK=$(ls "$ROOT/app/build/outputs/apk/release/"*.apk 2>/dev/null | head -1)
if [ -n "$APK" ]; then
    APK_BASE=$(basename "$APK")
    if [[ "$APK_BASE" =~ ^pixgo-1\.0\.0\.apk$ ]]; then
        lib_assert_eq "release APK 文件名规范" "pixgo-1.0.0.apk" "$APK_BASE"
    else
        lib_assert_eq "release APK 文件名规范" "pixgo-1.0.0.apk" "$APK_BASE" \
            "(发布前需重命名 → pixgo-1.0.0.apk)"
    fi
else
    lib_assert_eq "release APK 文件名规范" "pixgo-1.0.0.apk" "无 APK" \
        "(先跑 ./gradlew assembleRelease)"
fi

lib_report_end
exit $?
