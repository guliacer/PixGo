# 变更日志

本文档记录 PixGo 所有版本的重要变更。

格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/)，版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

---

## [Unreleased]

### 连接排查页与手机照片输入（2026-12-04，未发布）

- 连接排查首屏保留简短状态和关键建议，移除重复诊断说明、OTHER 品牌占位及重复告警；设备参数和日志收进详情。
- 重试连接作为底部主操作，重新检测降为文本入口；宽屏自动左右分栏，大字体支持换行与滚动，修复配置变化后返回被旧失败再次打开的问题。
- AI 原图与参考图直接使用系统照片选择器，保留已有素材复用；最多五张参考图，支持多选、单张替换和取消保留。
- 选中照片持久导入素材，原生格式保留原字节，其他可解码格式转换后预览，提供加载和失败反馈。
- MuMu 实际验收和真机离线边界见 `docs/integrations/CONNECTION_HELP_LAYOUT_VALIDATION.md` 与 `docs/integrations/PHONE_PHOTO_INPUT_VALIDATION.md`。

### 权限状态与重复授权修复（2026-12-04，未发布）

- 权限页实时核验媒体、通知及 USB 状态，已允许时显示完成；USB 未连接显示待连接。保留用户选择的部分媒体访问，运行时只请求缺失项。
- 首页 USB 导入直接进入连接检查，无设备只提示连接；已有设备授权时直接连接，不再必弹应用确认框。自动/手动路径共用按设备请求去重。
- 真机覆盖安装、MuMu 分支验收及真实相机边界见 `docs/integrations/PERMISSION_AUDIT_VALIDATION.md`。

### FTP 保存位置快捷入口（2026-12-04，未发布）

- FTP 卡片的文件夹与路径整行可点击，直接选择新的保存目录；未启动和正在接收时均可使用，不必跳到设置页。
- 复用现有保存设置和持久目录授权；确认后更新路径，取消保留原目录，选择或授权失败时提供重试反馈。
- 验收范围见 `docs/integrations/FTP_SAVE_LOCATION_VALIDATION.md`。

### 素材网格列数（2026-12-04，未发布）

- 素材和作品的网格按钮打开紧凑密度滑杆，固定显示 2 / 4 / 6 列刻度，当前选择由滑块位置表示，拖动直接调整；不使用大型菜单按钮，最大六列；工具栏仅保留网格图标和箭头，不重复显示列数。列表往返、照片查看与窗口变化保留选择。
- 按密度精简卡片：两列保留摘要，三列单行名称，四至六列专注照片，完整信息与收藏保留在大图查看器。
- 实测与边界见 `docs/integrations/ASSET_GRID_COLUMNS_VALIDATION.md`。

### 照片查看与完整信息（2026-12-04，未发布）

- 素材和作品使用全屏照片查看器，支持翻页、缩略图、缩放平移、收藏与归档，并保留打开原文件和带图进入修图。
- 照片信息在查看窗口内展示，保留照片，默认列出全部可用信息；点击文件名称复制完整名称，点击文件位置打开所在文件夹。
- 横屏/宽屏按可用窗口自动左右分栏，窄屏上下展示；修复详情背景遮住照片及修图后返回素材的问题。
- 详细构建、MuMu 交互与设备验收边界见 `docs/integrations/ASSET_PHOTO_VIEWER_VALIDATION.md`。

### AI 修图工作台视觉层级（2026-12-04，未发布）

- 统一原图与参考图区、风格预览和补充要求，固定分析入口；参考图可直接替换，模板库分类与标题固定、图库独立滚动。
- 模板预览关闭保留选择，明确应用才更新风格，同时保留原图、参考图和补充要求。
- 已有构建和 MuMu 证据及未验收的软件键盘遮挡见 `docs/integrations/AI_WORKSPACE_HIERARCHY_VALIDATION.md`；本项未新增模型请求。


### 手机显示比例与紧凑布局（2026-12-03，未发布）

- MuMu改为1320×2868、480dpi（约440×956dp）、100%字体；清除上一轮窄屏/大字体测试显示设置。
- 修图/生图切换并入顶部，缩短照片占位、风格摘要与补充要求；首页标题和导入入口收紧。
- 默认屏宽下风格三列方形预览，窄屏/大字体两列、宽面板四列；选择面板随内容收缩，完整预览保留适配和明确应用操作。
- 构建、设备截图与保留项见 `docs/integrations/PHONE_LAYOUT_VALIDATION.md`；仅MuMu安装验证，未发布。


### 摄影风格预览（2026-12-03，未发布）

- 为十类六十种摄影风格提供内置 WebP 示意图，图文一一对应，浏览无需网络或 API 调用。
- 风格选择改为图片卡片；点击查看完整大图和修图方向，明确应用后才更新风格。关闭预览保留原选择。
- 已选风格在工作台显示缩略图，并提供选中标记；窄屏自适应双列、大字体可滚动、横屏预览图文分栏。
- 预览由 Agnes 生图生成并明确标记为风格示意，不冒充用户原片的修图结果，不自动加入分析参考图。
- 保持版本、Room、权限、依赖和原始素材不变；验证记录见 `docs/integrations/AI_STYLE_PREVIEWS.md`。


### 摄影工作台布局重构（2026-12-03，未发布）

- 使用统一中性表面、墨绿强调色、原生排版与描边图标，调整按钮圆角和阴影；保留浅深色、自定义主题和字号偏好。
- 重组首页、素材、AI 修图、作品、设置五区导航；手机底栏、宽屏侧栏支持状态恢复和矮屏滚动。
- 首页、素材/作品、AI 步骤与服务配置、设置、传输/历史、导入与 Gallery、权限、缓存和引导采用统一布局。
- FTP 整页精简为必要连接参数、独立编辑表单、仅传输时显示的进度与懒加载照片栅格，移除重复展开卡片和非必要技术统计；保留复制、重置、接收、预览和双指缩放。
- 使用用户提供的真实人像照片在 MuMu 验证；具体结果和未验证边界见 `docs/integrations/UI_STUDIO_VALIDATION.md`。不修改应用版本、Room14、依赖与权限，不代表发布。

### AI 接口基础（2026-12-03，未发布）

- 新增服务/模型配置、Keystore 凭据、配置导入预览确认及多协议请求适配。
- 新增独立分析、提示词、两阶段修图、文生图/参考生图和真实 SSE 接口；模型能力与编辑/生图参数分别验证。
- WorkManager + Room 保存任务、输入摘要、版本和参数；支持取消、显式重试、进程中断恢复与本地结果恢复，避免自动重复计费请求。
- 新增作品版本/最终选择/收藏、只读分享与导出接口。用户要求 UI 后置，本轮保持当前布局。
- Room 13→14 保留数据迁移；应用仍为 1.0.1/code 2，不修改已发布标签。接口夹具联调不代表真实 AI 质量验收。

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
