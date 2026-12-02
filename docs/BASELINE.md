# PixGo 1.0.1 本地开发基线

整理日期：2026-12-02。版本事实源仍是 `app/build.gradle.kts`。这份基线用于后续功能开发，不表示已向用户发布新版。

## 锁定内容

| 项 | 固定值 |
| --- | --- |
| 应用 ID | `com.pixgo.app` |
| 应用版本 | `versionName 1.0.1` / `versionCode 2` |
| Android SDK | min 29 / compile 36 / target 36 / Build Tools 36.1.0 |
| Java / Kotlin | Java 17 / Kotlin 2.1.20 |
| Android Gradle / Gradle | AGP 8.9.3 / Gradle 8.11.1 |
| Compose BOM / KSP | 2025.05.01 / 2.1.20-1.0.31 |
| Hilt / Room | 2.55 / 2.7.0 |
| 数据库 | Room schema 10；保留迁移与历史 schema |

[`version-lock.json`](../version-lock.json) 锁定以上关键参数，并对依赖目录和 Room 10 schema 做 UTF-8/LF 规范化摘要校验。升级版本、依赖或数据库 schema 时，先按 AGENTS.md 记录方案，再有意更新事实源和锁文件。

## 工程用途和保留边界

PixGo 是 Android 相机照片快速传输应用：USB MTP/大容量存储导入、FTP 接收、本地浏览/预览、传输历史、设置和备份。保存目录和自动同步到相册是两项独立设置。项目继续按 `core/connection`、`core/transfer`、`core/file`、`core/security`、`data`、`viewmodel`、`ui` 分层。

本次移除了自动测试和 E2E 源文件、测试依赖、旧测试/发布脚本和说明、过期方案、设备日志与界面转储、数据库副本、损坏的 21 字节 APK、IDE 私有目录和构建缓存。初始清理清单共 35 个目标、14,501 个文件、487.54 MiB；验证后再次清理了本次构建生成的项目缓存。删除前在仓库外保存源码 ZIP、Git bundle 与本机残留副本。保留生产 `PixGoTestTags`、Room 迁移和 schema、baseline profile、三语 README 截图、品牌源素材、Gradle wrapper、本地 SDK 与签名配置。

用户要求移除测试文件，所以当前规则不保留测试源码或覆盖率门槛；新增/改动代码通过实际构建、lint、APK 检查和相关设备人工验证。构建不能证明真实 USB/FTP 相机链路。

## 构建入口

PowerShell 下运行：

```powershell
powershell -NoProfile -File .\scripts\build.ps1 -Mode Lock
powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug
powershell -NoProfile -File .\scripts\build.ps1 -Mode Baseline
powershell -NoProfile -File .\scripts\build.ps1 -Mode Release
```

脚本会先校验版本锁，在当前进程内选择有效 JDK（本机已验证 Android Studio JBR），然后执行 Gradle。`PIXGO_JAVA_HOME` 可指定其他 JDK。Baseline 运行 debug 构建、debug lint 与 release 构建；Release 运行 release lint 和 release 构建，并检查包名、版本、debuggable 标志、签名和体积。正式分发只使用签名的 R8/resource-shrunk `pixgo-1.0.1.apk`。

## 本次实际验证（2026-12-02）

- `scripts/build.ps1 -Mode Lock`：通过；PixGo 1.0.1 / code 2 / Room 10 和摘要相符。
- `scripts/build.ps1 -Mode Baseline`：通过；Gradle `:app:assembleDebug`、`:app:lintDebug`、`:app:assembleRelease` 成功。首次冷构建约 9 分 32 秒；改用 LF 摘要实现后复跑通过，任务可复用缓存。
- Release APK：`com.pixgo.app`，version 1.0.1/code 2，签名验证通过，7.86 MiB；SHA-256 `3d5487938fca8d3625e061d9c14caf0c2127cd8263c9a6f418e9e89e7c0af65d`。
- Debug lint 报告 67 条 Warning、14 条 Information、无 Error；包括既有 Compose API/建议、Gradle 依赖提醒、资源提示及 MINA 依赖的 TLS trust-manager 提示。此次没有改生产传输实现或依赖。
- 未执行测试套件（用户已要求移除）；未在手机安装应用，未连接相机或 FTP 发送端，USB/FTP 真机行为和数据迁移没有本次实测结论。
- 证据日志、APK 与校验和放在仓库外 `C:\Users\Admin\.frago\data\pixgo\20261202-baseline-cleanup\`；删除项汇总和回滚备份也位于该目录。
- 验证 APK 单独保存在该目录的 alidation-output。关闭 Gradle daemon 后清理了重建的 25 个 .gradle 文件、2 个根构建文件和 8,642 个 pp/build 文件，共约 256.33 MiB；构建日志、校验和、元数据和 lint 报告已保留。

## Git 状态与下一功能

当前开发分支为 `codex/prepare-feature-baseline`，由整理前 `main` 的 `3ea9d54` 起步。规则、锁文件和源码整理已创建本地回滚 commit；未创建新 Git tag，既有 `v1.0.0` 与 `v1.0.1` 标签未移动，也没有推送或发布。

下一功能从这个分支当前工作区继续，并按 AGENTS R02 在 `.Codex/plans/` 记录问题、影响、方案和可验证完成标准。先确认具体需求，再评审所需的代码/权限/数据边界；不要因为开始新功能自动递增应用版本。

## 回滚资料

仓库外的 `source-before.zip` 保存整理前受版本控制的源码快照，`repository-before.bundle` 保存完整 Git refs/历史，`removed-local-files/` 保存已移除的本机配置与调试文件副本，`cleanup-manifest.json` 记录路径、文件数与字节数。恢复时按 manifest 选择性还原，避免覆盖后续新功能修改。
