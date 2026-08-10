#!/bin/bash
# tests/scripts/r8-version-fact.sh
# 对应 docs/RELEASE_REGRESSION.md § R8 版本事实链 + 发布包形态（AGENTS R34.1）。
# 自动校验：Gradle versionName ↔ CHANGELOG 顶项 ↔ 发布 APK 命名/体积/非 debug。
# 用法: ./tests/scripts/r8-version-fact.sh
#
# 历史：V1.0.1 曾误将 assembleDebug 产物（~44MB）上传 GitHub Release，
# 本脚本将「仅 release + minify 体积门禁」固化为可重复检查。

set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib.sh"

ROOT=$(cd "$SCRIPT_DIR/../.." && pwd)
lib_report_begin "R8 版本事实链 + 发布包形态"

# ── 动态版本（唯一真相：app/build.gradle.kts）────────────────────────
GRADLE_VERSION=$(grep versionName "$ROOT/app/build.gradle.kts" | head -1 | sed 's/.*"\(.*\)".*/\1/')
if [ -z "$GRADLE_VERSION" ]; then
    lib_assert_eq "读取 Gradle versionName" "非空" "" "无法解析 versionName"
    lib_report_end
    exit $?
fi
echo "   当前 versionName=$GRADLE_VERSION"

# 1. Gradle versionName 自身可读（不再写死 1.0.0）
lib_assert_eq "Gradle versionName 非空" "ok" "ok"
# 粗校验 semver 形态
if [[ "$GRADLE_VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+([.-].*)?$ ]]; then
    lib_assert_eq "Gradle versionName 形态" "$GRADLE_VERSION" "$GRADLE_VERSION"
else
    lib_assert_eq "Gradle versionName 形态" "x.y.z" "$GRADLE_VERSION"
fi

# 2. CHANGELOG 顶项必须覆盖当前 versionName
CHANGELOG_TOP=$(grep -m1 -E "^## \[V" "$ROOT/CHANGELOG.md" | sed -E 's/^##[[:space:]]*//; s/[[:space:]]*$//')
if echo "$CHANGELOG_TOP" | grep -q "V${GRADLE_VERSION}"; then
    lib_assert_eq "CHANGELOG 顶项含 V${GRADLE_VERSION}" "present" "present"
else
    lib_assert_eq "CHANGELOG 顶项含 V${GRADLE_VERSION}" "V${GRADLE_VERSION}" \
        "${CHANGELOG_TOP:-未找到}"
fi

# 3. 应用内 About 文本（有 adb+设备才测；否则 skip，不因无设备让整脚本 exit 2）
ADB_BIN="${ADB:-adb}"
if command -v "$ADB_BIN" >/dev/null 2>&1; then
    SERIAL=$("$ADB_BIN" devices 2>/dev/null | awk '$2=="device"{print $1; exit}')
    if [ -z "$SERIAL" ]; then
        lib_assert_eq "About UI（可选设备）" "skip" "skip" "(无设备 — 人工核对 R8.1)"
    else
        ADB="$ADB_BIN"
        PID=$(lib_start_app "$SERIAL")
        if [ -z "$PID" ]; then
            lib_assert_eq "app 启动" "非空" "$PID" "未拿到 pid"
        else
            sleep 3
            UI_TEXT=$( "$ADB" -s "$SERIAL" shell uiautomator dump /sdcard/ui.xml 2>/dev/null \
                        && "$ADB" -s "$SERIAL" shell cat /sdcard/ui.xml 2>/dev/null )
            VER_RE=$(echo "$GRADLE_VERSION" | sed 's/\./\\./g')
            if echo "$UI_TEXT" | grep -q "$VER_RE"; then
                lib_assert_eq "About UI 出现 ${GRADLE_VERSION}" "present" "present"
            elif echo "$UI_TEXT" | grep -qi "pixgo"; then
                lib_assert_eq "About UI 出现 ${GRADLE_VERSION}" "present" \
                    "PixGo-无版本串" "导出 About 页再验证"
            else
                lib_assert_eq "About UI 出现 ${GRADLE_VERSION}" "present" "miss" \
                    "(uiautomator dump 失败)"
            fi
        fi
    fi
else
    lib_assert_eq "About UI（可选设备）" "skip" "skip" "(adb 不可用 — 人工核对 R8.1)"
fi

# 4. pre-release-check.sh 关键项（包装门禁含在第 8 项）
#    完整跑会 assemble + test，耗时长；默认跑完整检查。
#    设 PIXGO_R8_SKIP_PRERELEASE=1 可跳过（仅做本地静态项）。
if [ "${PIXGO_R8_SKIP_PRERELEASE:-0}" = "1" ]; then
    lib_assert_eq "pre-release-check.sh（可选完整跑）" "skip" "skip" \
        "(PIXGO_R8_SKIP_PRERELEASE=1 — 本脚本仍校验 packaging 静态项)"
elif command -v bash >/dev/null; then
    if bash "$ROOT/scripts/pre-release-check.sh" >/tmp/pixgo-prerelease.out 2>&1; then
        lib_assert_eq "pre-release-check.sh 退出码 0" "0" "0"
    else
        lib_assert_eq "pre-release-check.sh 退出码 0" "0" "非0" \
            "$(tail -8 /tmp/pixgo-prerelease.out)"
    fi
else
    lib_assert_eq "pre-release-check.sh（可选完整跑）" "skip" "skip" "(bash 缺失)"
fi

# 5. release APK 形态：路径 / 命名 / 体积 / 非 debug（AGENTS R34.1）
EXPECTED_NAME="pixgo-${GRADLE_VERSION}.apk"
MAX_RELEASE_MB=20
WARN_RELEASE_MB=15

# 5a. build.gradle release 必须 minify + shrink
RELEASE_BLOCK=$(grep -A20 'buildTypes' "$ROOT/app/build.gradle.kts" | grep -A12 'release {' || true)
if echo "$RELEASE_BLOCK" | grep -q 'isMinifyEnabled = true'; then
    lib_assert_eq "release.isMinifyEnabled" "true" "true"
else
    lib_assert_eq "release.isMinifyEnabled" "true" "false/missing"
fi
if echo "$RELEASE_BLOCK" | grep -q 'isShrinkResources = true'; then
    lib_assert_eq "release.isShrinkResources" "true" "true"
else
    lib_assert_eq "release.isShrinkResources" "true" "false/missing"
fi

# 5b. 只认 release 目录产物
APK=$(ls "$ROOT/app/build/outputs/apk/release/"*.apk 2>/dev/null | head -1 || true)
DEBUG_APK=$(ls "$ROOT/app/build/outputs/apk/debug/"*.apk 2>/dev/null | head -1 || true)

if [ -n "$DEBUG_APK" ]; then
    echo "   ℹ️  存在 debug 产物（禁止作为 Release 资产）: $(basename "$DEBUG_APK")"
fi

if [ -z "$APK" ]; then
    lib_assert_eq "release APK 存在" "$EXPECTED_NAME" "无 APK" \
        "(先跑 ./gradlew assembleRelease)"
else
    APK_BASE=$(basename "$APK")
    # 路径不得含 debug
    case "$APK" in
        *debug*|*Debug*)
            lib_assert_eq "release APK 路径无 debug" "clean" "debug-in-path:$APK"
            ;;
        *)
            lib_assert_eq "release APK 路径无 debug" "clean" "clean"
            ;;
    esac
    case "$APK_BASE" in
        *debug*|*Debug*)
            lib_assert_eq "release APK 文件名无 debug" "clean" "$APK_BASE"
            ;;
        *)
            lib_assert_eq "release APK 文件名无 debug" "clean" "clean"
            ;;
    esac

    # 体积门禁：>20MB 失败（典型 debug ~40MB）；≤20 通过，>15 仅日志
    APK_SIZE_MB=$(du -m "$APK" | cut -f1 | tr -d '[:space:]')
    if ! [[ "$APK_SIZE_MB" =~ ^[0-9]+$ ]]; then
        APK_SIZE_MB=0
    fi
    if [ "$APK_SIZE_MB" -gt "$MAX_RELEASE_MB" ]; then
        lib_assert_eq "release APK 体积 ≤${MAX_RELEASE_MB}MB" "ok" \
            "${APK_SIZE_MB}MB" "疑似未 minify 或误用 debug（历史 ~44MB）"
    else
        lib_assert_eq "release APK 体积 ≤${MAX_RELEASE_MB}MB" "ok" "ok"
        if [ "$APK_SIZE_MB" -gt "$WARN_RELEASE_MB" ]; then
            echo "   ⚠️  体积 ${APK_SIZE_MB}MB > ${WARN_RELEASE_MB}MB，请复核是否已 minify"
        else
            echo "   ✅ 体积 ${APK_SIZE_MB}MB（基线 minify ≈7–9MB）"
        fi
    fi

    # 发布名：Gradle 默认 app-release*.apk 可接受为构建产物；
    # 上传 GitHub Releases 前必须复制为 pixgo-x.y.z.apk（此处仅提醒，不硬失败）
    if [ "$APK_BASE" = "$EXPECTED_NAME" ]; then
        lib_assert_eq "release APK 可为发布名或待重命名" "ok" "ok"
        echo "   ✅ 已是发布名: $EXPECTED_NAME"
    elif [[ "$APK_BASE" =~ ^app-release(-unsigned)?\.apk$ ]]; then
        lib_assert_eq "release APK 可为发布名或待重命名" "ok" "ok"
        echo "   ⚠️  构建名 $APK_BASE → 上传前: cp \"$APK\" $EXPECTED_NAME"
    else
        lib_assert_eq "release APK 可为发布名或待重命名" \
            "pixgo-*.apk|app-release*.apk" "$APK_BASE"
    fi
fi

lib_report_end
exit $?
