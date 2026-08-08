#!/bin/bash
# tests/scripts/r3-fd-stable.sh
# 对应 docs/RELEASE_REGRESSION.md § R3 UsbMtpClient fd 泄漏。
# 流程：启动 app → 浏览前采样 fd 基线 → 运行期间不操作时再次采样 → 比较差值是否在阈值。
# 注：脚本不模拟 USB 浏览操作，需要人在场滚动缩略图 > 60s；脚本只负责采集证据。
# 用法: ./tests/scripts/r3-fd-stable.sh [--duration 60]

set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib.sh"

DURATION=60
while [ $# -gt 0 ]; do
    case "$1" in
        --duration) DURATION=$2; shift 2 ;;
        *) shift ;;
    esac
done

lib_report_begin "R3 UsbMtpClient fd 泄漏"
lib_require_adb
SERIAL=$(lib_device_serial)

PID=$(lib_start_app "$SERIAL")
[ -z "$PID" ] && { lib_assert_eq "app 启动" "非空" "$PID"; lib_report_end; exit $?; }
lib_assert_eq "app 启动" "非空" "$PID"

mkdir -p tests/out
BASELINE_LOG=tests/out/r3-baseline-fd.txt
SAMPLE_LOG=tests/out/r3-sample-fd.txt

FD0=$(lib_fd_count "$SERIAL" "$PID")
lib_assert_eq "启后 fd 基线 > 0" "non-zero" "${FD0:-zero}"

echo "   ← 现在请在设备上长会话浏览（滚动缩略图 / 进 PhotoViewer 重复）约 ${DURATION}s"
echo "   ← 脚本将采样结束后不再操作期间的 fd 变化"
sleep "$DURATION"
FD1=$(lib_fd_count "$SERIAL" "$PID")
echo "   fd baseline=$FD0 ，${DURATION}s 后=$FD1"

# 由于期间用户手动操作，允许自然小范围起伏。泄漏的真迹象是差值 > 30
THRESHOLD=30
DIFF=$((FD1 - FD0))
if [ "$DIFF" -gt "$THRESHOLD" ]; then
    lib_assert_eq "fd 累积差值 ≤ $THRESHOLD" "<=$THRESHOLD" ">$DIFF" \
        "(diff=${DIFF}, base=${FD0}, post=${FD1})"
else
    lib_assert_eq "fd 累积差值 ≤ $THRESHOLD" "<=$THRESHOLD" "$DIFF"
fi

# 失败恢复 - 抓最后 50 行相关日志
if [ "$REPORT_FAIL" -gt 0 ]; then
    lib_collect_log "$SERIAL" 50 "too many open files" > tests/out/r3-veto.log
    [ -s tests/out/r3-veto.log ] \
        && echo "   📜 见 tests/out/r3-veto.log（含 'too many open files'）"
fi

lib_report_end
exit $?
