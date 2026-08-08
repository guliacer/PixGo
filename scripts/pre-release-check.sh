#!/bin/bash
# PixGo 发布前检查脚本
# 用途：在发布新版本前自动验证版本号、文档、构建等关键项

set +e   # 整脚本允许命令失败（grep / gradlew 失败走 else 分支汇总计数）

echo "================================================"
echo "   PixGo 发布前检查"
echo "================================================"
echo ""

# 提取版本号
VERSION=$(grep 'versionName' app/build.gradle.kts | sed 's/.*"\(.*\)".*/\1/')
VERSION_CODE=$(grep 'versionCode' app/build.gradle.kts | sed 's/.*= \([0-9]*\).*/\1/')

echo "📦 当前版本: $VERSION (code: $VERSION_CODE)"
echo ""

# 检查项
ERRORS=0
WARNINGS=0

# 1. 检查 CHANGELOG
echo "1️⃣  检查 CHANGELOG.md..."
if grep -q "## \[V$VERSION\]" CHANGELOG.md; then
    echo "   ✅ CHANGELOG 已更新到版本 V$VERSION"
else
    echo "   ❌ CHANGELOG 未包含版本 V$VERSION"
    ERRORS=$((ERRORS + 1))
fi

# 2. 检查 Git Tag
echo "2️⃣  检查 Git Tag..."
if git tag 2>/dev/null | grep -q "^v$VERSION$"; then
    echo "   ✅ Git tag v$VERSION 已创建"
else
    echo "   ⚠️  Git tag v$VERSION 未创建（发布时需要）"
    WARNINGS=$((WARNINGS + 1))
fi

# 3. 检查包名一致性（仅匹配旧包名 com.pixgo 末尾非 .app 的引用）
echo "3️⃣  检查包名一致性..."
BAD_PKG=$(find app/src/main/java/com/pixgo/app -name "*.kt" \
    -exec grep -lE "com\.pixgo[^.a-z]" {} \; 2>/dev/null)
if [ -n "$BAD_PKG" ]; then
    echo "   ❌ 发现旧包名引用 com.pixgo"
    echo "$BAD_PKG" | head -3
    ERRORS=$((ERRORS + 1))
else
    echo "   ✅ 包名一致（com.pixgo.app）"
fi

# 4. 检查文档中的非法 Java 包名引用（排除产品名 PixGo）
echo "4️⃣  检查文档包名引用..."
# 匹配 "com.pixgo" 但排除合法 "com.pixgo.app"，已知合法项视为通过
BAD_DOC=$(grep -iE "com\.pixgo([^.]|$)" CLAUDE.md README.md 2>/dev/null | grep -v "com\.pixgo\.app")
if [ -n "$BAD_DOC" ]; then
    echo "   ❌ 文档中发现旧包名引用:"
    echo "$BAD_DOC" | head -3
    ERRORS=$((ERRORS + 1))
else
    echo "   ✅ 文档包名一致"
fi

# 5. 检查版本号一致性（兼容 CLAUDE.md 的 **项目**: 与 PROJECT_DEVELOPMENT_PLAN 的 V1.0.0）
echo "5️⃣  检查版本号统一性..."
# 取文档里第一个出现的版本号串；若它本就无 V 前缀，则补 V
RAW=$(grep -hoE "V?1\.[0-9]+\.[0-9]+" CLAUDE.md PROJECT_DEVELOPMENT_PLAN.md 2>/dev/null | head -1)
case "$RAW" in
    V*) DOC_VERSION="$RAW" ;;
    *)  DOC_VERSION="V$RAW" ;;
esac
if [ "$DOC_VERSION" == "V$VERSION" ]; then
    echo "   ✅ 文档版本号一致: $DOC_VERSION"
else
    echo "   ⚠️  文档版本号不一致: ${DOC_VERSION:-（未找到）} vs V$VERSION"
    WARNINGS=$((WARNINGS + 1))
fi

# 6. 尝试构建 Debug（用退出码判定，--quiet 会吞掉 BUILD SUCCESSFUL 文本）
echo "6️⃣  验证 Debug 构建..."
if ./gradlew assembleDebug --console=plain >/tmp/pixgo-debug.log 2>&1; then
    echo "   ✅ Debug 构建成功"
else
    echo "   ❌ Debug 构建失败（见 /tmp/pixgo-debug.log）"
    ERRORS=$((ERRORS + 1))
fi

# 7. 尝试构建 Release（可选，如果签名配置正确）
echo "7️⃣  验证 Release 构建..."
if ./gradlew assembleRelease --console=plain >/tmp/pixgo-release.log 2>&1; then
    echo "   ✅ Release 构建成功"

    # 检查 APK 文件（release 输出名可能是 app-release / app-release-unsigned）
    APK_PATH=$(ls app/build/outputs/apk/release/*.apk 2>/dev/null | head -1)
    if [ -n "$APK_PATH" ]; then
        APK_SIZE=$(du -h "$APK_PATH" | cut -f1)
        echo "   📦 APK 已生成: $APK_PATH ($APK_SIZE)"

        # 检查 APK 大小（警告如果超过 50MB）
        APK_SIZE_MB=$(du -m "$APK_PATH" | cut -f1)
        if [ "$APK_SIZE_MB" -gt 50 ]; then
            echo "   ⚠️  APK 体积较大: ${APK_SIZE_MB}MB"
            WARNINGS=$((WARNINGS + 1))
        fi
    else
        echo "   ⚠️  APK 未找到"
        WARNINGS=$((WARNINGS + 1))
    fi
else
    echo "   ⚠️  Release 构建失败（可能缺少签名配置）"
    WARNINGS=$((WARNINGS + 1))
fi

# 8. 检查测试
echo "8️⃣  运行单元测试..."
if ./gradlew test --console=plain >/tmp/pixgo-test.log 2>&1; then
    echo "   ✅ 单元测试通过"
else
    echo "   ⚠️  单元测试失败或跳过（见 /tmp/pixgo-test.log）"
    WARNINGS=$((WARNINGS + 1))
fi

# 9. 检查 Lint
echo "9️⃣  运行 Lint 检查..."
if ./gradlew lintDebug --console=plain >/tmp/pixgo-lint.log 2>&1; then
    echo "   ✅ Lint 检查通过"
else
    echo "   ⚠️  Lint 发现问题（见 /tmp/pixgo-lint.log）"
    WARNINGS=$((WARNINGS + 1))
fi

echo ""
echo "================================================"
echo "   检查结果"
echo "================================================"
echo ""
echo "✅ 通过项: $((9 - ERRORS - WARNINGS))"
echo "⚠️  警告项: $WARNINGS"
echo "❌ 错误项: $ERRORS"
echo ""

if [ $ERRORS -eq 0 ]; then
    echo "🎉 所有关键检查通过！"
    if [ $WARNINGS -gt 0 ]; then
        echo "⚠️  有 $WARNINGS 个警告，建议修复后再发布。"
        echo ""
        echo "继续发布请运行："
        echo "  git tag v$VERSION"
        echo "  git push origin v$VERSION"
    else
        echo "✨ 完美！可以发布。"
        echo ""
        echo "发布步骤："
        echo "  1. git tag v$VERSION"
        echo "  2. git push origin v$VERSION"
        echo "  3. 上传 APK 到 GitHub Releases"
    fi
    echo "================================================"
    exit 0
else
    echo "❌ 发现 $ERRORS 个错误，必须修复后才能发布。"
    echo "================================================"
    exit 1
fi
