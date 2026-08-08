#!/bin/bash
# tests/scripts/lib.sh
# PixGo E2E 测试公共库
# 提供给 r3-*.sh / r7-*.sh / r8-*.sh 复用的 adb 封装、设备检测、断言、报告写入。

set -u

PKG="${PIXGO_PKG:-com.pixgo.app}"
MAIN_ACTIVITY="${PIXGO_ACTIVITY:-com.pixgo.app.MainActivity}"
ADB="${ADB:-adb}"

# ---- 颜色 ----
if [ -t 1 ]; then
    C_GREEN="\033[32m"; C_RED="\033[31m"; C_YELLOW="\033[33m"; C_RESET="\033[0m"
else
    C_GREEN=""; C_RED=""; C_YELLOW=""; C_RESET=""
fi

# ---- 检测 adb 与至少一台设备 ----
lib_require_adb() {
    command -v "$ADB" >/dev/null 2>&1 || {
        echo -e "${C_RED}❌ adb 不可用（PATH 中找不到 adb）。安装 Android Platform Tools 后重试。${C_RESET}" >&2
        exit 2
    }
    local count
    count=$("$ADB" devices 2>/dev/null | grep -c "device$")
    if [ "$count" -lt 1 ]; then
        echo -e "${C_YELLOW}⚠️  无设备连接（adb devices 未显示 device）。插上设备、开 USB 调试后重试。${C_RESET}" >&2
        exit 2
    fi
}

# ---- 取设备唯一 id（取第一台 device 的 serial）----
lib_device_serial() {
    "$ADB" devices 2>/dev/null | awk '$2=="device"{print $1; exit}'
}

# ---- 取应用进程 pid（未运行返回空）----
lib_app_pid() {
    local serial=$1
    "$ADB" -s "$serial" shell pidof "$PKG" 2>/dev/null | tr -d '\r'
}

# ---- 计数应用打开的 fd 数 ----
lib_fd_count() {
    local serial=$1
    local pid=$2
    [ -z "$pid" ] && { echo ""; return; }
    "$ADB" -s "$serial" shell "ls /proc/$pid/fd 2>/dev/null | wc -l" 2>/dev/null | tr -d '\r'
}

# ---- 简单断言：相等就 ✅，不等就 ❌ ----
# 用法: lib_assert_eq <name> <expected> <actual> [<detail>]
lib_assert_eq() {
    local name=$1 expected=$2 actual=$3 detail=${4:-}
    if [ "$expected" = "$actual" ]; then
        echo -e "${C_GREEN}✅ $name${C_RESET}"
        REPORT_PASS=$((REPORT_PASS + 1))
        REPORT_LAST_DETAIL=""
    else
        echo -e "${C_RED}❌ $name${C_RESET}　期望: $expected　实际: $actual　${detail:+$detail}"
        REPORT_FAIL=$((REPORT_FAIL + 1))
        REPORT_LAST_DETAIL="$detail"
    fi
}

lib_assert_ne() {
    local name=$1 unexpected=$2 actual=$3 detail=${4:-}
    if [ "$actual" != "$unexpected" ]; then
        echo -e "${C_GREEN}✅ $name${C_RESET}"
        REPORT_PASS=$((REPORT_PASS + 1))
        REPORT_LAST_DETAIL=""
    else
        echo -e "${C_RED}❌ $name${C_RESET}　不应等于: $unexpected　实际: $actual　${detail:+$detail}"
        REPORT_FAIL=$((REPORT_FAIL + 1))
        REPORT_LAST_DETAIL="$detail"
    fi
}

# ---- 启动 MainActivity ----
lib_launch_app() {
    local serial=$1
    "$ADB" -s "$serial" shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
}

# ---- 启动应用并等待 pid 出现（最长 15s）----
lib_start_app() {
    local serial=$1
    local pid
    "$ADB" -s "$serial" shell am force-stop "$PKG" 2>/dev/null
    lib_launch_app "$serial"
    for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
        pid=$(lib_app_pid "$serial")
        [ -n "$pid" ] && { echo "$pid"; return 0; }
        sleep 1
    done
    echo ""
}

# ---- 清屏缓存 + 触发 MainActivity ----
lib_clear_log() {
    local serial=$1
    "$ADB" -s "$serial" logcat -c 2>/dev/null
}

# ---- 抓取最近 N 行 logcat（过滤应用相关）----
lib_collect_log() {
    local serial=$1 lines=${2:-200} pattern=${3:-}
    if [ -n "$pattern" ]; then
        "$ADB" -s "$serial" logcat -d -v brief 2>/dev/null \
            | grep -iE "$pattern" | tail -n "$lines" | tr -d '\r'
    else
        "$ADB" -s "$serial" logcat -d -v brief 2>/dev/null \
            | grep -iE "$PKG|usb ftp transfer backup thumbnail" \
            | tail -n "$lines" | tr -d '\r'
    fi
}

# ---- 输出初始化（每个 r*.sh 一份）----
REPORT_PASS=0
REPORT_FAIL=0
REPORT_LAST_DETAIL=""
REPORT_NAME=""

lib_report_begin() {
    REPORT_NAME=$1
    echo "── $REPORT_NAME ──"
}

lib_report_end() {
    echo "── $REPORT_NAME : PASS=$REPORT_PASS FAIL=$REPORT_FAIL ──"
    # 返回码：失败>0 错误尤其含 FAIL 时为 1
    [ "$REPORT_FAIL" -gt 0 ] && return 1 || return 0
}
