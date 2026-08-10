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

# 7. 尝试构建 Release（必须；对外包只能来自 release 产物）
echo "7️⃣  验证 Release 构建..."
RELEASE_APK=""
if ./gradlew assembleRelease --console=plain >/tmp/pixgo-release.log 2>&1; then
    echo "   ✅ Release 构建成功"

    # 只认 release/ 目录；忽略 debug 输出（历史事故：误传 ~44MB debug 包）
    RELEASE_APK=$(ls app/build/outputs/apk/release/*.apk 2>/dev/null | head -1)
    if [ -n "$RELEASE_APK" ]; then
        APK_SIZE=$(du -h "$RELEASE_APK" | cut -f1)
        echo "   📦 Release APK: $RELEASE_APK ($APK_SIZE)"
    else
        echo "   ❌ Release 目录下未找到 APK（app/build/outputs/apk/release/）"
        ERRORS=$((ERRORS + 1))
    fi
else
    echo "   ❌ Release 构建失败（见 /tmp/pixgo-release.log；无 keystore 时应仍产出 unsigned release）"
    ERRORS=$((ERRORS + 1))
fi

# 8. 发布包形态门禁（禁止 debug / 未 minify 包上架）
#    基线：V1.0.0/V1.0.1 minify+shrink ≈ 7–9MB；debug 未压缩 DEX ≈ 40MB+
echo "8️⃣  校验发布 APK 形态（禁止 debug）..."
MAX_RELEASE_MB=20
WARN_RELEASE_MB=15
EXPECTED_NAME="pixgo-$VERSION.apk"

# 8a. release buildType 必须开启 minify + shrinkResources
if grep -A20 'buildTypes' app/build.gradle.kts | grep -A12 'release {' | grep -q 'isMinifyEnabled = true'; then
    echo "   ✅ release.isMinifyEnabled = true"
else
    echo "   ❌ release 未启用 isMinifyEnabled = true（禁止发布未混淆包）"
    ERRORS=$((ERRORS + 1))
fi
if grep -A20 'buildTypes' app/build.gradle.kts | grep -A12 'release {' | grep -q 'isShrinkResources = true'; then
    echo "   ✅ release.isShrinkResources = true"
else
    echo "   ❌ release 未启用 isShrinkResources = true"
    ERRORS=$((ERRORS + 1))
fi

# 8b. 不得存在「把 debug 当发布物」的命名/路径
DEBUG_APK=$(ls app/build/outputs/apk/debug/*.apk 2>/dev/null | head -1)
if [ -n "$DEBUG_APK" ]; then
    echo "   ℹ️  检测到 debug 产物（仅供开发，禁止上传 Releases）: $DEBUG_APK"
fi

if [ -n "$RELEASE_APK" ]; then
    APK_BASE=$(basename "$RELEASE_APK")
    # 路径或文件名含 debug → 硬失败
    case "$RELEASE_APK" in
        *debug*|*Debug*)
            echo "   ❌ 发布候选路径含 debug，拒绝: $RELEASE_APK"
            ERRORS=$((ERRORS + 1))
            ;;
    esac
    case "$APK_BASE" in
        *debug*|*Debug*)
            echo "   ❌ 发布候选文件名含 debug，拒绝: $APK_BASE"
            ERRORS=$((ERRORS + 1))
            ;;
    esac
    # 必须来自 release 输出目录
    case "$RELEASE_APK" in
        */apk/release/*|*\apk\release\*)
            echo "   ✅ APK 位于 release 输出目录"
            ;;
        *)
            echo "   ❌ APK 不在 app/build/outputs/apk/release/ 下: $RELEASE_APK"
            ERRORS=$((ERRORS + 1))
            ;;
    esac

    APK_SIZE_MB=$(du -m "$RELEASE_APK" | cut -f1 | tr -d '[:space:]')
    # 非数字时兜底
    if ! [[ "$APK_SIZE_MB" =~ ^[0-9]+$ ]]; then
        APK_SIZE_MB=0
    fi
    if [ "$APK_SIZE_MB" -gt "$MAX_RELEASE_MB" ]; then
        echo "   ❌ Release APK 过大: ${APK_SIZE_MB}MB（上限 ${MAX_RELEASE_MB}MB）"
        echo "      典型原因：误用 assembleDebug / 未开启 minify。"
        echo "      正确：./gradlew assembleRelease → 仅上传 release/ 下产物，重命名为 $EXPECTED_NAME"
        ERRORS=$((ERRORS + 1))
    elif [ "$APK_SIZE_MB" -gt "$WARN_RELEASE_MB" ]; then
        echo "   ⚠️  Release APK 偏大: ${APK_SIZE_MB}MB（建议 ≤${WARN_RELEASE_MB}MB，历史 minify 包约 7–9MB）"
        WARNINGS=$((WARNINGS + 1))
    else
        echo "   ✅ Release APK 体积正常: ${APK_SIZE_MB}MB（≤${MAX_RELEASE_MB}MB）"
    fi

    if [ "$APK_BASE" = "$EXPECTED_NAME" ]; then
        echo "   ✅ 文件名已是发布名: $EXPECTED_NAME"
    else
        echo "   ⚠️  构建产物名为 $APK_BASE；上传 GitHub Releases 前请复制/重命名为 $EXPECTED_NAME"
        echo "      例: cp \"$RELEASE_APK\" \"dist/$EXPECTED_NAME\""
        WARNINGS=$((WARNINGS + 1))
    fi
else
    echo "   ❌ 无 Release APK 可校验（先修复步骤 7）"
    # 已在步骤 7 计 ERROR，此处不重复加，避免双计；仅提示
fi

# 9. 检查测试
echo "9️⃣  运行单元测试..."
if ./gradlew test --console=plain >/tmp/pixgo-test.log 2>&1; then
    echo "   ✅ 单元测试通过"
else
    echo "   ⚠️  单元测试失败或跳过（见 /tmp/pixgo-test.log）"
    WARNINGS=$((WARNINGS + 1))
fi

# 10. 检查 Lint
echo "🔟  运行 Lint 检查..."
if ./gradlew lintDebug --console=plain >/tmp/pixgo-lint.log 2>&1; then
    echo "   ✅ Lint 检查通过"
else
    echo "   ⚠️  Lint 发现问题（见 /tmp/pixgo-lint.log）"
    WARNINGS=$((WARNINGS + 1))
fi

TOTAL_CHECKS=10
echo ""
echo "================================================"
echo "   检查结果"
echo "================================================"
echo ""
echo "检查项数: $TOTAL_CHECKS"
echo "⚠️  警告项: $WARNINGS"
echo "❌ 错误项: $ERRORS"
echo ""

if [ $ERRORS -eq 0 ]; then
    echo "🎉 所有关键检查通过！"
    echo ""
    echo "发布 APK 铁律（勿再犯）："
    echo "  • 只上传 assembleRelease 产物（outputs/apk/release/）"
    echo "  • 禁止 app-debug.apk / debug 目录 / 未 minify 的大包"
    echo "  • 上传前命名: $EXPECTED_NAME"
    if [ -n "$RELEASE_APK" ]; then
        echo "  • 当前 release 产物: $RELEASE_APK"
    fi
    if [ $WARNINGS -gt 0 ]; then
        echo ""
        echo "⚠️  有 $WARNINGS 个警告，建议修复后再发布。"
        echo ""
        echo "继续发布请运行："
        echo "  git tag v$VERSION"
        echo "  git push origin v$VERSION"
    else
        echo ""
        echo "✨ 完美！可以发布。"
        echo ""
        echo "发布步骤："
        echo "  1. git tag v$VERSION"
        echo "  2. git push origin main && git push origin v$VERSION"
        echo "  3. 将 release APK 重命名为 $EXPECTED_NAME 后上传 GitHub Releases"
        echo "  4. 附 checksums（sha256）"
    fi
    echo "================================================"
    exit 0
else
    echo "❌ 发现 $ERRORS 个错误，必须修复后才能发布。"
    echo "================================================"
    exit 1
fi
