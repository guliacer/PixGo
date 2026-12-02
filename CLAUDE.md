# PixGo 开发入口

项目规则以 [AGENTS.md](./AGENTS.md) 为准。本文件只保留日常开发入口，避免重复维护一套约束。

当前基线：**1.0.1 / versionCode 2 / Room schema 10**，整理日期 **2026-12-02**。版本事实源是 `app/build.gradle.kts`；依赖以 `gradle/libs.versions.toml` 为准，`version-lock.json` 负责阻止基线意外漂移。

## 产品和代码

PixGo 是 Android 相机照片传输应用，当前包含 USB MTP/大容量存储导入、FTP 接收、本地文件与预览、传输历史、偏好设置和备份。保存目录与自动同步到系统相册是两个独立设置。FTP 凭据由安全组件管理，不能写死、明文持久化或输出到日志。

- `core/connection/`：设备识别、USB 和连接诊断。
- `core/transfer/`：USB/FTP 传输、导入收尾、队列和恢复。
- `core/file/`、`core/security/`、`core/backup/`：文件、凭据和备份。
- `data/`、`di/`、`viewmodel/`、`ui/`：Room、依赖注入、页面状态和 Compose 界面。
- `app/schemas/`：数据库历史 schema，必须保留；`photo/` 与 `assets/branding/` 是正式产品资产。

架构保持 UI → ViewModel → repository/core，版本目录集中管理依赖。新增功能、schema、权限、安全或依赖变更先按 AGENTS R02 在 `.Codex/plans/` 记录问题、影响、方案和验收要求；重要决定归档到 `docs/decisions/`。

## 锁定的工具链

| 项 | 当前值 |
| --- | --- |
| Android SDK | min 29 / compile 36 / target 36 |
| Build Tools / Java target | 36.1.0 / 17 |
| AGP / Gradle | 8.9.3 / 8.11.1 |
| Kotlin / KSP | 2.1.20 / 2.1.20-1.0.31 |
| Compose BOM / Hilt / Room | 2025.05.01 / 2.55 / 2.7.0 |

## 日常验证

```powershell
powershell -NoProfile -File .\scripts\build.ps1 -Mode Lock
powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug
powershell -NoProfile -File .\scripts\build.ps1 -Mode Baseline
powershell -NoProfile -File .\scripts\build.ps1 -Mode Release
git diff --check
```

脚本先校验版本锁，再为本次进程选择可用 JDK；可通过 `PIXGO_JAVA_HOME` 指定。Debug 执行 assembleDebug 和 lintDebug；Baseline 另构建 release；Release 执行 lintRelease、assembleRelease 及 APK 门禁。SDK 和签名保留在本机 `local.properties`、`keystore.properties`，不能提交。

用户于 2026-12-02 明确要求移除测试文件，当前不保留测试源码、E2E 脚本和测试依赖。普通功能开发不得自行重建套件。生产 `PixGoTestTags`、baseline profile 和 Room 迁移不属于测试残留。不能用空 `gradlew test` 作为验证结论；构建、lint 与实际设备行为要分别报告。

## 发布和后续开发

对外仅使用签名且压缩的 `app/build/outputs/apk/release/pixgo-1.0.1.apk`，脚本检查包名、版本、非 debuggable、签名及体积，并输出 `checksums.txt`。发布前执行 [发布核对清单](./docs/RELEASE_CHECKLIST.md)。本次仅建立本地开发基线，不能因此宣称已发布。

新功能从 `codex/prepare-feature-baseline` 当前整理后的工作区继续，并按 AGENTS R02 为具体需求建方案。版本与依赖升级单独评审，不因整理或普通开发自动递增版本。更多细节见 [基线说明](./docs/BASELINE.md)、[开发状态](./PROJECT_DEVELOPMENT_PLAN.md) 和 [ADR-0007](./docs/decisions/ADR-0007-development-baseline.md)。
