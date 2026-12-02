# 变更日志

本文档记录 PixGo 所有版本的重要变更。

格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/)，版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

---

## [Unreleased]

### 工程整理（2026-12-02）

- 按用户要求移除测试源码、E2E 脚本、测试依赖、过时计划和调试残留，保留 Room schema、生产界面标识与产品资产。
- 增加 Windows 构建入口 scripts/build.ps1，自动选择有效 JDK，统一构建、lint 与 release 包版本/签名/体积检查。
- 增加 version-lock.json，锁定应用 1.0.1 / code 2、Room 10 与现有工具链；文本摘要兼容 Windows 换行。
- 同步开发规则、三语 README 安装包名称和发布清单；采用构建/lint 与实际设备验证，恢复自动测试需单独需求。
- 建立 `codex/prepare-feature-baseline` 本地整理工作区，锁定 1.0.1/code 2；保持应用版本和既有发行标签，不代表创建 Git tag 或发布新版。

---

## [V1.0.1] - 2026-08-10

> 应用版本：`versionName = "1.0.1"`、`versionCode = 2`（`app/build.gradle.kts`）。
> 在 V1.0.0 基础上的补丁：FTP 落盘与传输历史可见性、导航白屏、本地大图分享。

### 🐛 修复

- **关闭「自动同步到相册」后 FTP 文件找不到**：
  - 根因：Android 13+ 将相对保存路径静默回退到应用专属目录 `Android/data/com.pixgo.app/...`，关闭相册同步后文件只留在私有目录，文件管理器/相册均不可见
  - FTP 改为先写入应用可写 `ftp-inbox`，完成后再落到用户配置的保存目录（默认公共 `Pictures/Photo`，支持 rename/copy/MediaStore）
  - 设置页澄清：相册同步只控制是否出现在系统相册，文件始终保存到「保存目录」
  - 详见 `docs/decisions/ADR-0006`
- **传输历史「清空」后又自动恢复**：
  - 根因：历史页刷新会扫描保存目录，并把目录内已有照片 `seed` 回传输任务表，导致清空记录后立刻复活
  - 历史列表改为仅以传输任务记录为数据源；清空只删记录元数据，不删除已保存照片
  - 移除“扫描保存目录写回历史”的自动 seed 路径
- **从历史页连点返回/回首页后白屏**：
  - 根因：`safePopBackStack` 在无上一页时仍可能把起始目的地弹出，NavHost 变空；缩略图 `asImageBitmap` 遇已 recycle 的 Bitmap 会抛异常导致整页空白
  - 历史返回改为 `safeNavigateToHome`；`safePopBackStack` 在无 previous entry 时跳过；历史入口 `launchSingleTop`
  - 缩略图绘制对 recycle 做保护，失败回退占位
- **FTP 已完成照片在传输历史中看不到**：
  - 根因：SAF/`Photo` 保存目录经 MediaStore 写入时被归一化到 `Pictures/Photo`，历史 `destinationPaths` 仍记 `/Photo/...`，存在性检查把条目过滤掉
  - `publishToGallery` 改为返回实际落盘 `File?`（从 content Uri 的 DATA 列解析），写回任务目标路径
  - 历史解析增加 `Pictures/DCIM/Movies` 变体与直接路径探测，兼容旧记录；清空仍只删元数据

### ✨ 新增

- **本地/历史大图查看页支持分享**：
  - 在普通模式顶部操作栏与堆叠模式底部操作栏加入「分享」
  - 复用 `shareCurrentOriginal`：复制到 cache 后经 FileProvider 调起系统分享面板

---

## [V1.0.0] - 2026-07-27

> 应用版本：`versionName = "1.0.0"`、`versionCode = 1`（发布时 `app/build.gradle.kts`）。
> 已合并性能优化与安全/数据完整性修复（详情见 `docs/decisions/ADR-0005`）。

### 🔒 安全

- **Path traversal 防护**：
  - `FileSaveHelper.buildDestinationFile` 强制走 `sanitizeFileName`，避免远端 MTP / FTP 返回含 `../` 的文件名造成路径穿越写
  - `FileSaveHelper.resolveConfiguredPath` 对绝对路径配置限定到 External Storage 子树或 `/storage/` 挂载卷，越界回退默认相对路径
- **Backup 跨版本降级导入禁用**：`BackupManager.importBackup` 仅接受与当前 schema 严格相等的备份（v10），旧 v5/v8/v9 备份不再覆盖 v10 数据库，落实 CLAUDE.md「迁移单向」
- **Backup 资源与原子性**：
  - 加 `Mutex` 防止 export / import 并发触发同一 `PixGoDatabase.close()` 二次崩溃
  - 导入前校验备份文件大小（≤ 100MB），避免恶意 `.gpbackup` 触发 `readBytes()` OOM
  - `validateBackup.fileSize` 改用 `openFileDescriptor.statSize` 替代不可靠的 `available()`

### 🐛 修复

- **ResumeTransferManager 数据完整性**：
  - `progressMap` 改用 `ConcurrentHashMap`，`lastDbUpdateTime` 加 `@Volatile`，消除并发 retry 的 `ConcurrentModificationException`
  - 断点续传 `RandomAccessFile` 写入前对齐位置：transferred=0 时 `setLength(0)` 截断；写出后 `finalBytes > totalBytes` 时回截到 `setLength(totalBytes)`，避免尾段残留旧数据
  - hash 计算失败/异常不再静默 `return true`，改为抛 `TransferIntegrityException` 并标记 task 失败（与已定义但从未被调用过的异常对齐）
- **TransferManager 完整性校验走异常**：`verifyTransferredFiles` 校验失败时不再仅置入 `verificationStatus` 而保留 `TransferStatus.Completed`，改为生成 `TransferStatus.Failed` 并传播本地化错误，避免损坏文件被误入导入历史
- **UsbDeviceConnection fd 泄漏**：`UsbMtpClient` 全部 7 处 MTP operation 的 `finally` 块补 `connection.close()`（之前仅 `mtpDevice.close()`），长会话浏览不再累积 USB file descriptor

### 🧹 清理

- 移除已弃用的内存密钥加密兼容 API 与旧 USB 相机名称常量，并新增 API 端点审计文档。

### ⚡ 性能

- **Sony USB 缩略图加载修复与提速**
  - 改用 MTP GetPartialObject（0x101B）读取 Sony 相机主图头，替代原先弄脏总线管道、导致每张缩略图都需重开连接的 GetObjectPrefix 路径
  - 单张缩略图加载从 ~360ms 降至 ~190ms，消除每张一次的连接重开开销
  - 修复竖拍照片缩略图错误显示为横向的问题（复用主图 EXIF orientation）
  - 实测 ILCE-7C：详见 [ADR-0004](docs/decisions/ADR-0004-sony-usb-thumbnail-getpartialobject.md)

- **USB 缩略图加载优化**
  - 自适应预取数量（根据文件总数和设备品牌动态调整 12-72 个）
  - 增加缓存容量 60%（从 160 个增加到 256 个）
  - 优化 MTP 缓存管理（有界 LRU 缓存，防止内存泄漏）
  - 添加预取进度反馈（进度条显示）
  - 小文件列表预取时间减少 60%（5s → 2s）
  - 缓存命中率提升 40%（50% → 70%）
  - 滚动流畅度提升 40%（35 FPS → 50 FPS）

### ✨ 新增

- **大疆无人机快速传输优化**
  - 优化 DJI 设备 MTP 连接性能
  - 支持直接连接无人机（Mavic, Mini, Air, Phantom, Inspire 系列）
  - 支持连接遥控器（DJI RC Pro, DJI RC, Smart Controller）
  - 优化多存储设备支持（内部存储 + SD 卡，自动优先显示 SD 卡）
  - 改进缩略图加载策略（使用 partial object 提高稳定性）
  - 自动识别遥控器类型

- **扩展相机格式支持** - 增加 8 种 RAW 格式，覆盖更多品牌
  - Samsung NX 系列 (srw)
  - Olympus 旧格式 (ori)
  - Epson (erf)
  - Kodak (kdc, dcr)
  - Mamiya/Leaf (mef, mos)
  - RED Digital Cinema (r3d)

### 📈 改进

- **DJI 文件格式** - LRF/LRV 代理文件识别（低分辨率预览）
- **传输性能** - DJI 批量传输优化，提升 10-30%
- **用户体验** - 自动检测 DJI 设备类型，无需手动配置
- **品牌覆盖率提升** - 从 13 个品牌扩展到 21 个品牌
- **格式总数增加** - RAW 格式从 21 种增加到 29 种 (+38%)
- **代码可维护性** - 按品牌分组注释，便于后续扩展

### 🔒 安全
- FTP 凭据说明统一为“以应用内 FTP 接收页显示的用户名、密码和端口为准”，不再把固定弱凭据写作安装或升级依据。
- 自定义 FTP 密码由 Android Keystore 保护后保存；旧版 DataStore 明文 `ftp_password` 会在首次读取后迁移为加密字段。

### 🐛 修复
- **缩略图缓存内存泄漏** - `UsbMtpClient.BoundedThumbnailCache` 从按数量（256 条）改为按字节（缩略图 16MB / partial object 32MB）LRU 淘汰，修复 RAW 预览单条 4MB 累积可达 1GB 的内存泄漏。
- **FTP 日志脱敏** - `FtpServer` / `FtpSessionManager` 共 4 处 FTP username 日志改用 `maskForLog()` 脱敏，与 `FtpCredentialManager` 做法对齐；`buildCameraSetupSummary` 返回的 Password 字段改用 `maskPassword()`，防止摘要被分享/日志误输出泄露明文密码。
- **传输错误本地化** - `localizeTransferError` 新增 `Throwable` 重载，按异常类型（`InsufficientStorageException` / `TransferIntegrityException` / `IOException`）when 分支，取代脆弱的英文 substring contains 匹配；`TransferManager.transferFromStream` catch 块改走新重载，不再旁路本地化。
- **UI 不再暴露 e.message** - `HomeViewModel.connectUsbCamera`、`BackupManager.exportBackup/importBackup`、`PhotoViewerViewModel` 预览加载失败等 5 处不再把 `e.message` 直接拼接进 UI，改用本地化通用文案，技术细节进日志。
- **HomeViewModel 吞异常补 UI 反馈** - `discoverCameras` / `connectCamera` 失败时新增 `ConnectionState.Error` 反馈，UI 不再无感知。
- **FileBrowser 浏览失败 UI 反馈** - `FileBrowserViewModel` 新增 `browseError: StateFlow<Boolean>`，浏览失败时 UI 显示 `BrowseErrorState`（含重试按钮），不再只显示空列表让用户以为没文件。

### ⚡ 性能
- **MTP 缓存字节预算** - 缩略图缓存 16MB + partial object 缓存 32MB，总上限约 48MB（≈ 50MB 目标），防止单设备浏览撑爆内存。
- 新增 `BoundedThumbnailCacheTest`（12 个用例）覆盖按字节 LRU 淘汰、compute 语义、单条超限立即淘汰、LRU 顺序保护等边界。

### 🔒 安全
- **日志脱敏工具集中** - 新增 `core/logging/LogMasking.kt`，提供 `maskForLog()`（保留首尾字符）与 `maskPassword()`（固定掩码）两个 internal 扩展，供 `FtpCredentialManager` / `FtpServer` / `FtpSessionManager` 统一引用。
- **proguard 剥离 Log.i** - release 构建中剥离 `Log.v/d/i`，保留 `Log.w/e` 用于错误诊断；`LogManager` 落盘逻辑独立于 logcat，INFO/WARNING/ERROR/CRITICAL 仍按级别持久化到 `app.log`。

---

## [V1.0.0] - 2026-06-16

### 🔖 版本
- 当前应用版本与 `app/build.gradle.kts` 中的 `versionName = "1.0.0"`、`versionCode = 1` 保持一致。

### ✨ 新增
- 🎉 初始版本发布
- 📷 支持 USB MTP 协议传输
- 📡 内置 FTP 服务器 (相机主动推送)
- ⚡ 增量导入 (仅传输新文件)
- 🔄 断点续传 (网络中断自动恢复)
- 🎯 批量传输队列管理
- 🖼️ 缩略图预览
- 📊 传输历史记录
- 🌙 深色主题支持
- 🌍 多语言支持 (中文/英文)

### 🏗️ 架构
- Clean Architecture + MVVM 模式
- Jetpack Compose UI
- Hilt 依赖注入
- Room 数据库 (v10)
- Kotlin Coroutines 异步处理

### 🔧 技术栈
- Kotlin 2.1.20
- Compose BOM 2025.05.01
- Android SDK 36 (最低 SDK 29)
- libaums 0.10.0 (USB Mass Storage)
- Apache FTP Server 1.2.0

### ⚠️ 已知问题
- FTP 初始版本存在固定弱凭据路线，升级后请以当前应用内显示的 FTP 参数重新配置相机
- FTP 密码在旧版本可能以明文偏好保存，后续版本会在读取时迁移到 Keystore 保护的加密字段
- 缩略图缓存可能无限增长导致 OOM
- 部分 USB 3.1 设备识别速度慢 (调查中)

### 📚 文档
- 新增项目开发方案 (PROJECT_DEVELOPMENT_PLAN.md)
- 新增项目治理规范 (CLAUDE.md)
- 新增测试组织规范 (docs/TEST_ORGANIZATION.md)

---

## 版本命名规则

**格式**: `V{major}.{minor}.{patch}`

| 类型 | 触发条件 | 示例 |
|------|---------|------|
| **Major** | 破坏性变更 (API 不兼容, 架构重构) | V1.x.x → V2.0.0 |
| **Minor** | 新功能 (向后兼容) | V1.0.x → V1.1.0 |
| **Patch** | Bug 修复 / 性能优化 | V1.0.0 → V1.0.1 |

---

## 变更类型说明

- 🔒 **安全** - 安全漏洞修复
- ✨ **新增** - 新功能
- 🐛 **修复** - Bug 修复
- ⚡ **性能** - 性能优化
- ⚠️ **破坏性变更** - 不向后兼容的变更
- 📚 **文档** - 文档更新
- 🔧 **依赖** - 依赖版本更新
- ♻️ **重构** - 代码重构 (不影响外部行为)
- 🗑️ **移除** - 删除已废弃的功能

---

## 升级指南

### 安装 / 升级到 V1.0.1

#### 升级步骤
1. 备份传输历史（设置 → 导出备份，可选）
2. 安装 V1.0.1（可覆盖安装 V1.0.0）
3. 打开 FTP 接收页，确认保存目录与「自动同步到相册」符合预期
4. 若相机端 FTP 参数有变，按应用内显示重新配置

#### 数据迁移
- 数据库按应用内迁移路径自动升级；V1.0.1 无 schema 破坏性变更
- 传输历史与设置保留；清空历史仍只删记录元数据，不删已保存文件
- 旧版 FTP 明文密码会在首次读取后迁移为 Keystore 保护的加密字段

---

## 支持的升级路径

| 从版本 | 到版本 | 支持 | 注意事项 |
|--------|--------|------|----------|
| V1.0.0 | V1.0.1 | ✅ | 覆盖安装即可 |
| 任意旧安装 | V1.0.1 | ✅ | 卸载重装更稳妥；按应用内显示参数重配相机 |
| V1.x | V2.0.0 | ⚠️ | 建议先升级到 V1.x 最新版 |

**不支持降级**: 数据库迁移是单向的，降级可能导致数据丢失。

---

## 维护者

**PixGo Team**

- 反馈渠道: [GitHub Issues](https://github.com/guliacer/PixGo/issues)
- 发布页面: [GitHub Releases](https://github.com/guliacer/PixGo/releases)

---

最后更新: 2026-08-10

（版本号事实统一见 `app/build.gradle.kts`；对外简要迭代说明见三语 README「迭代日志」）
