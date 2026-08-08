#!/bin/bash
# tests/scripts/r7-browse-error.sh
# 对应 docs/RELEASE_REGRESSION.md § R7 浏览失败 UI 反馈。
# 流程：启动 app → 强制 FileBrowserViewModel 进入失败场景（USB 断开模拟）→ 抓取 logcat 中
#      `browseError` / `BrowseErrorState` / `ConnectionState.Error` 痕迹，至少 1 次。
# 半自动：脚本只签到错误状态被设置；UI 是否显示重试按钮留给人看。
# 用法: ./tests/scripts/r7-browse-error.sh

set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib.sh"

lib_report_begin "R7 浏览失败 UI 反馈"
lib_require_adb
SERIAL=$(lib_device_serial)

PID=$(lib_start_app "$SERIAL")
lib_assert_eq "app 启动" "非空" "$PID" "$([ -z "$PID" ] && echo 没起 pid)"
[ -z "$PID" ] && { lib_report_end; exit $?; }

lib_clear_log "$SERIAL"
echo "   ← 现请在设备上多次进出 FileBrowser、拔插 USB、复现失败场景"
echo "   ← 脚本收集 20s 内的日志关联关键字"
sleep 20

LOG=$(lib_collect_log "$SERIAL" 80 \
    "browseError|BrowseErrorState|ConnectionState.Error|FileBrowserViewModel")

mkdir -p tests/out
echo "$LOG" > tests/out/r7-error-log.txt

if [ -n "$LOG" ]; then
    lib_assert_eq "至少 1 处错误态日志痕" "non-empty" "non-empty"
    echo "   📜 关键行（前 3 行）：" >&2
    echo "$LOG" | head -3 | sed 's/^/      /' >&2
else
    lib_assert_eq "至少 1 处错误态日志痕" "non-empty" "empty" \
        "(检查 tests/out/r7-error-log.txt 是否出现 BrowseErrorState)"
fi

lib_report_end
exit $?
