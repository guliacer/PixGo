# PixGo 项目开发约束

**项目**: PixGo - Android 相机照片快速传输应用  
**版本**: V1.0.1  
**最后更新**: 2026-08-10

---

## 🎯 项目愿景

PixGo 不仅是一个功能列表，而是一个**可持续维护的产品**。我们把"项目可持续维护"当成产品能力来做。

---

## 📋 核心原则

### 1. 变更管理

**明确的变更入口**：什么能直接改，什么必须先提案，边界清楚。

#### 可直接修改
- ✅ Bug 修复（不改变公开 API）
- ✅ 性能优化（保持向后兼容）
- ✅ UI 调整（不改变核心流程）
- ✅ 日志和注释补充
- ✅ 测试用例添加

#### 需要提案评审
- ⚠️ 新增功能或 API
- ⚠️ 架构变更
- ⚠️ 数据库 schema 修改
- ⚠️ 安全和权限相关
- ⚠️ 第三方依赖添加/升级
- ⚠️ 破坏性变更

#### 提案流程
1. 在 `.Codex/plans/` 下创建方案文档（与 AGENTS.md 一致；`.claude/` 为工具私有工作区，不入库）
2. 说明：问题、影响、方案、完成标准
3. 评审通过后实施
4. 完成后归档到 `docs/decisions/`

---

### 2. Roadmap 规范

Roadmap 不是空泛愿景，而是**问题、影响、动作、完成标准**。

#### 禁止的写法 ❌
```
- 提升用户体验
- 优化性能
- 增强稳定性
```

#### 正确的写法 ✅
```
**问题**: USB 缩略图加载慢（5-10 秒）
**影响**: 用户体验差，40-60% 缓存命中率
**动作**: 
  - 自适应预取（根据设备和文件数）
  - 有界 LRU 缓存（256 个）
  - 进度反馈
**完成标准**:
  - 小列表预取 < 3 秒
  - 缓存命中率 > 70%
  - 编译通过，真机验证
```

---

### 3. 变更归档

每个重要变更都有归档，能追溯当时为什么这么设计。

**归档位置**: `docs/decisions/ADR-NNNN-title.md`

**模板**:
```markdown
# ADR-0001: 使用自适应预取优化缩略图加载

## 状态
已实施 (2026-06-17)

## 背景
USB 缩略图加载固定预取 48 个文件，小列表浪费时间，大列表缓存不足。

## 决策
实施自适应预取：
- Sony: 48 个
- DJI: 32 个
- 小列表（≤20）: 全部
- 大列表（>100）: +20%

## 后果
✅ 小列表快 60%
✅ 缓存命中率提升 40%
⚠️ 大列表略慢 1 秒（可接受）

## 备选方案
1. 并行预取 - 风险高，未实施
2. 固定增加到 72 - 小列表慢，未采纳
```

---

### 4. 优先级原则

**安全、权限、审计、发布、可观测 > 功能**

#### 优先级排序
1. **P0 - 安全和权限**
   - FTP 弱密码修复
   - Android Keystore 集成
   - 权限审计

2. **P1 - 核心功能和性能**
   - USB 传输性能
   - 缩略图加载优化
   - 数据库迁移

3. **P2 - 用户体验**
   - UI 改进
   - 进度反馈
   - 错误提示

4. **P3 - 增强功能**
   - 新格式支持
   - 新设备支持
   - 可选功能

---

### 5. 测试意识

核心业务链路有闭环测试，不只测单个函数。

#### 测试金字塔
```
        E2E Tests (5%)
       /              \
    Integration (15%)
   /                    \
  Unit Tests (80%)
```

#### 必须有测试的场景
- ✅ 文件传输流程（USB + FTP）
- ✅ 设备连接和识别
- ✅ 文件类型判断
- ✅ 缩略图加载
- ✅ 数据库操作

#### 测试文件组织
```
app/src/test/              # 单元测试
app/src/androidTest/       # 集成测试
tests/                     # E2E 测试脚本
```

**禁止**: 测试文件直接放项目根目录

---

### 6. 前端后台管理

按"操作状态"治理，关注真实管理效率和误操作风险。

#### 状态设计原则
- **明确状态**: 每个操作有清晰的状态（进行中、成功、失败）
- **可撤销**: 危险操作提供撤销机制
- **审计日志**: 关键操作记录审计日志

#### 操作分类
```kotlin
sealed class OperationState {
    object Idle : OperationState()
    data class InProgress(val progress: Float) : OperationState()
    data class Success(val result: Any) : OperationState()
    data class Failed(val error: String) : OperationState()
}
```

---

### 7. 发布事实统一

版本号、changelog、前端版本、后端 about、tag 不让它们各飘各的。

#### 版本号源头
**唯一真相**: `app/build.gradle.kts`

```kotlin
android {
    defaultConfig {
        versionCode = 2
        versionName = "1.0.1"
    }
}
```

#### 同步检查点
- [ ] `CHANGELOG.md` 更新
- [ ] Git tag `v1.0.1`
- [ ] About 页面显示 `1.0.1`
- [ ] 发布说明准备
- [ ] APK 文件名 `pixgo-1.0.1.apk`
- [ ] **对外 APK 来自 `assembleRelease`（非 debug）**；体积 ≤20MB（minify 基线 ~8MB）
- [ ] `release { isMinifyEnabled = true; isShrinkResources = true }`

#### 发布包铁律（AGENTS R34.1）
- ✅ 只上传 `app/build/outputs/apk/release/` 产物，重命名为 `pixgo-${versionName}.apk`
- ❌ 禁止 `app-debug.apk` / `outputs/apk/debug/` / 文件名含 `debug`
- ❌ 禁止把「能安装的 debug 包」当正式版（历史事故：~44MB debug 误上架）
- 门禁脚本：`scripts/pre-release-check.sh` 第 8 项；`tests/scripts/r8-version-fact.sh`

#### 发布前检查脚本
```bash
#!/bin/bash
# 完整实现见 scripts/pre-release-check.sh（含 release 包形态门禁）

VERSION=$(grep "versionName" app/build.gradle.kts | cut -d'"' -f2)
echo "检查版本号统一性: $VERSION"

grep -q "## \[V$VERSION\]" CHANGELOG.md || echo "❌ CHANGELOG 未更新"
git tag | grep -q "v$VERSION" || echo "⚠️ Git tag 未创建"

./gradlew assembleRelease
APK=$(ls app/build/outputs/apk/release/*.apk | head -1)
# 禁止 debug 路径/命名；体积 >20MB 视为未 minify，阻断
case "$APK" in *debug*) echo "❌ 禁止 debug 包"; exit 1;; esac
SIZE_MB=$(du -m "$APK" | cut -f1)
[ "$SIZE_MB" -gt 20 ] && echo "❌ APK ${SIZE_MB}MB > 20MB（疑似 debug）" && exit 1
echo "✅ 发布包检查通过 → 重命名为 pixgo-$VERSION.apk 再上传"
```

---

### 8. 明确"不做什么"

避免项目被大重构、大 UI 重做、新功能冲动带偏。

#### 不做列表
- ❌ **不做完全重写**: 渐进式重构，不推倒重来
- ❌ **不做大 UI 改版**: 除非有明确的用户反馈和 A/B 测试数据
- ❌ **不做过度抽象**: 3 次重复再抽象，不提前优化
- ❌ **不做技术炫技**: 新技术需要明确的收益和风险评估
- ❌ **不做无人维护的功能**: 每个功能有明确的负责人

#### 功能边界
```
PixGo 专注于：
✅ USB 快速传输
✅ FTP 接收
✅ 基础文件管理

不做：
❌ 复杂图片编辑
❌ 云存储同步
❌ 社交分享
❌ AI 功能（除非有明确需求）
```

---

## 🏗️ 架构约束

### 代码组织

```
app/src/main/java/com/pixgo/app/
├── core/                   # 核心逻辑
│   ├── connection/         # 连接管理（USB, FTP）
│   ├── file/              # 文件操作
│   ├── transfer/          # 传输逻辑
│   └── logging/           # 日志
├── ui/                    # UI 组件
│   ├── screens/           # 页面
│   ├── components/        # 可复用组件
│   └── theme/             # 主题
├── viewmodel/             # ViewModel
├── repository/            # 数据仓库
└── di/                    # 依赖注入
```

### 命名规范

**Kotlin**:
- 类: `PascalCase`
- 方法: `camelCase`
- 常量: `UPPER_SNAKE_CASE`
- 私有成员: `_camelCase` (可选)

**文件**:
- Kotlin: `PascalCase.kt`
- 资源: `snake_case.xml`
- 布局: `activity_main.xml`, `fragment_browser.xml`

---

## 🔒 安全约束

### 敏感数据处理

**禁止**:
- ❌ 明文存储密码
- ❌ 日志输出敏感信息
- ❌ 硬编码密钥

**要求**:
- ✅ 使用 Android Keystore
- ✅ FTP 密码加密存储
- ✅ 日志脱敏处理

### 权限最小化

```kotlin
// 仅请求必要权限
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" />

// 不滥用权限
❌ android.permission.ACCESS_FINE_LOCATION  // 不需要
❌ android.permission.CAMERA                // 不需要
```

---

## 📦 依赖管理

### 添加依赖规范

**检查清单**:
- [ ] 是否有更轻量的替代方案？
- [ ] 依赖维护状态如何？
- [ ] 许可证是否兼容？
- [ ] 是否增加显著的 APK 体积？
- [ ] 是否有安全漏洞？

**示例**:
```kotlin
// ✅ 使用官方库
implementation("androidx.core:core-ktx:1.12.0")

// ⚠️ 需要评审
implementation("com.squareup.okhttp3:okhttp:4.12.0")

// ❌ 过时的库
implementation("com.android.support:appcompat-v7:28.0.0")
```

---

## 🚀 发布流程

### 1. 准备阶段
- [ ] 版本号确定
- [ ] CHANGELOG 更新
- [ ] 测试通过
- [ ] 代码审查

### 2. 构建阶段
```bash
# Debug 构建（仅开发/真机调试，禁止上传 Releases）
./gradlew assembleDebug

# Release 构建（对外唯一合法来源；无 keystore 时为 unsigned）
./gradlew assembleRelease
# 产物: app/build/outputs/apk/release/*.apk
```

### 3. 验证阶段
- [ ] 安装测试（多设备）— 可用 debug；**上架前必须再用 release 包装一次**
- [ ] 核心功能验证
- [ ] 性能测试
- [ ] 内存泄漏检查
- [ ] `bash scripts/pre-release-check.sh`（含第 8 项：非 debug / ≤20MB / minify）

### 4. 发布阶段
- [ ] Git tag 创建
- [ ] 将 **release** APK 重命名为 `pixgo-${versionName}.apk`（勿用 app-debug.apk）
- [ ] 体积目视：约 7–12MB；若 ~40MB+ 则停，说明拿成了 debug
- [ ] GitHub Release 发布 + APK + checksums
- [ ] 发布说明

### 5. 监控阶段
- [ ] 崩溃率监控
- [ ] 用户反馈收集
- [ ] 性能指标跟踪

---

## 🔍 代码审查标准

### 必查项
1. **功能正确性**: 是否解决了问题？
2. **测试覆盖**: 是否有测试？
3. **性能影响**: 是否有性能回归？
4. **安全性**: 是否引入安全风险？
5. **可维护性**: 代码是否易读易维护？

### 可选项
- 代码风格（有 lint 检查）
- 注释完整性
- 文档更新

---

## 📊 可观测性

### 日志级别

```kotlin
appLogger.debug()   // 调试信息，仅 Debug 构建
appLogger.info()    // 重要信息流
appLogger.warning() // 警告，可恢复的错误
appLogger.error()   // 错误，需要关注
```

### 关键指标

**性能指标**:
- USB 连接时间
- 文件传输速度
- 缩略图加载时间
- 内存占用

**业务指标**:
- 传输文件数
- 传输成功率
- 用户活跃度

---

## 🎓 新成员指南

### 快速开始
1. 阅读 `README.md`
2. 阅读本文档（`CLAUDE.md`）
3. 运行 `./gradlew assembleDebug`
4. 查看 `docs/` 了解架构

### 开发工作流
1. 创建功能分支
2. 编写代码和测试
3. 运行 `./gradlew test`
4. 提交前运行 `./gradlew lint`
5. 创建 Pull Request

---

## 📝 文档维护

### 文档清单
- `README.md` - 对外产品说明（简体中文，SuYan 风格）
- `README.en.md` - 英语版 README
- `README.ja.md` - 日语版 README（排在英语之后）
- `photo/` - README 演示截图资产
- `CLAUDE.md` - 本文档，开发约束
- `AGENTS.md` - AI Coder 规则字典
- `CHANGELOG.md` - 版本变更
- `docs/decisions/` - ADR 归档
- `docs/RELEASE_REGRESSION.md` - 发布回归清单（人工目视项的唯一真相）
- `docs/TEST_ORGANIZATION.md` - 测试文件组织规范
- `docs/API_ENDPOINT_AUDIT.md` - API / 端点审计
- `tests/` - 真机半自动回归脚本
- `.Codex/plans/` - 临时方案

### README 格式约束（对齐 SuYan）

根目录 README **必须**按 [SuYan](https://github.com/guliacer/SuYan) 产品说明结构书写，禁止退回「纯功能 bullet + 技术栈表」。

**固定顺序**:
1. 居中标题区（语言切换、定位、能力短句、导航锚点、徽章）
2. 主界面截图 + 简短说明
3. 开源提示引用块
4. 核心亮点
5. 功能全景（按使用顺序：首页 → USB → FTP → 历史预览 → 设置）
6. 快速开始
7. 常见问题（`<details>`）
8. 架构 / 安全 / 致谢 / 许可

**多语言**:
- `README.md`（中）→ `README.en.md`（英）→ `README.ja.md`（日）
- 三种语言互相链接；结构与截图保持一致，只翻译文案

**截图**:
- 统一放 `photo/`，有序命名（`01-home.webp` …）
- 统一 WebP（q95、保留原分辨率），不提交原始 PNG
- 用相对路径 `./photo/xxx.webp`
- 手机截图建议 `width="360"`
- 截图跟在对应模块后，不堆到文末

**边界**:
- 版本与技术栈事实以 `app/build.gradle.kts`、`gradle/libs.versions.toml` 为准
- 保存目录 ≠ 自动同步到相册（两者独立）
- 开发约束写 `AGENTS.md` / `CLAUDE.md`，不塞进 README 主体

完整规则见 `AGENTS.md` 的 **R38**。

### 更新频率
- `CHANGELOG.md` - 每次发布
- `README.md` / `README.en.md` / `README.ja.md` - 功能/截图/对外说明变更时同步三语
- `CLAUDE.md` - 规则变更时
- `docs/decisions/` - 重要决策时

---

## ✅ 完成的定义

一个任务被认为"完成"当且仅当：

1. ✅ 功能实现并符合需求
2. ✅ 单元测试通过（覆盖率 > 80%）
3. ✅ 集成测试通过
4. ✅ 代码审查通过
5. ✅ 文档更新（CHANGELOG, 必要时更新 ADR）
6. ✅ 性能指标达标
7. ✅ 无已知安全漏洞
8. ✅ 真机验证通过

---

**维护者**: PixGo Team  
**最后审核**: 2026-08-08  
**下次审核**: 2026-09-17（季度审核）
