# PixGo 开发状态

更新：2026-12-02。当前整理保持 **1.0.1 / code 2**，数据库 **Room 10**。源码存在与设备验证是不同状态，本文不把历史验证当作当前结果。

## 已有产品范围

| 能力 | 主要源码 |
| --- | --- |
| USB MTP/大容量存储识别、浏览、导入 | `core/connection/usb/`、`core/transfer/TransferManager.kt` |
| FTP 接收与凭据管理 | `core/transfer/FtpServer.kt`、`FtpSessionManager.kt`、`core/security/` |
| 保存目录、相册同步、导入收尾 | `core/file/FileSaveHelper.kt`、`core/transfer/TransferImportFinalizer.kt` |
| 文件预览、传输历史与恢复 | `core/file/`、`core/transfer/`、`viewmodel/`、`data/` |
| 主题、中英日文、设置与备份 | `ui/theme/`、`core/data/SettingsRepository.kt`、`core/backup/` |

上述路径相对 `app/src/main/java/com/pixgo/app/`。产品继续聚焦相机到手机传输和基础文件管理；云同步、重度编辑、社交平台集成与 AI 功能需要独立需求和方案。

## 当前工程基线

- Gradle 与 Android 参数以 `app/build.gradle.kts`、`gradle/libs.versions.toml`、wrapper 为准；工具链与 schema 摘要纳入 `version-lock.json`。
- 按用户要求移除自动测试、过时计划、设备转储、数据库副本和损坏 APK；保留生产代码、迁移、签名配置与产品素材。
- 统一使用 `scripts/build.ps1` 校验版本、选择 JDK、构建、lint 并检查 release APK。
- 本次本地验证结果与限制记录在 [BASELINE.md](./docs/BASELINE.md)。已有发行标签 `v1.0.0`、`v1.0.1` 保持原指向；整理仍在 `codex/prepare-feature-baseline` 工作区，尚未创建新 commit/tag。
- GitHub 当前发布状态未在本次任务中核验；本地整理不等同于发布新版。

## 下一个功能的入口

当前尚未指定新功能。确定需求后，从基线标签建立 `codex/` 分支，在 `.Codex/plans/` 记录：

1. 用户要解决的问题、实际使用场景与影响面。
2. 复用的 manager/repository、页面入口，以及数据和权限变化。
3. 可观察的验收标准、构建/lint 命令与真实 USB/FTP 验证方法。
4. 版本策略、兼容性、升级恢复和回滚方式。

只在具体需求命中性能瓶颈时优化缓存、预取或大文件职责，避免在功能准备阶段做无边界重构。版本升级与数据库变更按 [AGENTS.md](./AGENTS.md) 审核，并同步锁文件和变更日志。

## 常用资料

[产品说明](./README.md) · [开发规则](./AGENTS.md) · [构建入口](./CLAUDE.md) · [发布核对](./docs/RELEASE_CHECKLIST.md) · [变更日志](./CHANGELOG.md) · [决策记录](./docs/decisions/)
