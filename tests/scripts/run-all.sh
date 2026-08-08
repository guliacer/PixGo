#!/bin/bash
# tests/scripts/run-all.sh
# 跑 r3 / r7 / r8 三个回归脚本，聚合成 Markdown 报告。
# 用法: ./tests/scripts/run-all.sh [--report-out tests/out/report.md]

set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

REPORT_OUT="tests/out/report-$(date +%Y%m%d-%H%M%S).md"
PASS_TOTAL=0
FAIL_TOTAL=0
declare -a RESULTS
declare -a NAMES=("R3 UsbMtpClient fd 泄漏" "R7 浏览失败 UI 反馈" "R8 版本事实链")
declare -a SCRIPTS=("r3-fd-stable.sh" "r7-browse-error.sh" "r8-version-fact.sh")

mkdir -p tests/out

for i in "${!SCRIPTS[@]}"; do
    name="${NAMES[$i]}"
    script="${SCRIPTS[$i]}"
    echo ""
    echo "=========================================="
    echo "  执行 $name"
    echo "=========================================="
    out=$(bash "$SCRIPT_DIR/$script" 2>&1)
    rc=$?
    echo "$out"
    if [ "$rc" -eq 0 ]; then
        PASS_TOTAL=$((PASS_TOTAL + 1))
        RESULTS+=("- [x] $name — PASS (${rc})")
    else
        FAIL_TOTAL=$((FAIL_TOTAL + 1))
        RESULTS+=("- [ ] $name — FAIL (${rc}; 见上输出)")
    fi
done

cat > "$REPORT_OUT" <<EOF
# PixGo E2E 回归报告

- 执行时间: $(date '+%F %T')
- 总计: ${#SCRIPTS[@]}　通过: $PASS_TOTAL　失败: $FAIL_TOTAL

## 结果

EOF
for r in "${RESULTS[@]}"; do echo "$r" >> "$REPORT_OUT"; done

cat >> "$REPORT_OUT" <<EOF

## 命令

\`\`\`bash
./tests/scripts/install.sh app/build/outputs/apk/debug/app-debug.apk
./tests/scripts/run-all.sh
\`\`\`
EOF

echo ""
echo "=========================================="
echo "  总计: $PASS_TOTAL 通过 / $FAIL_TOTAL 失败"
echo "  报告: $REPORT_OUT"
echo "========================================="
[ "$FAIL_TOTAL" -gt 0 ] && exit 1 || exit 0
