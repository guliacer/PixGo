# ADR-0005：Backup 跨版本降级导入禁用与完整性加固

## 状态
已实施 (2026-07-27)

## 背景
全项目审查发现 `BackupManager.importBackup` 仅拒绝 `version > 10`，允许旧 v5/v8/v9 备份文件直接覆盖 v10 数据库。这违反 CLAUDE.md「迁移单向、不允许降级」约束——旧 schema 缺失新表会让下一次 Room 自动迁移处于未定义状态，且导入端 `input.readBytes()` 无大小限制，恶意构造的超大 `.gpbackup` 触发 OOM。

此外 `BackupManager` 是 `@Singleton` 单实例，未加互斥保护 `PixGoDatabase.close()`，并发两次 export/import 会导致 db 重复 close 抛 `IllegalStateException`，DAO Flow 在途读也会异常。

`FileSaveHelper.buildDestinationFile` 未做 fileName sanitize，`resolveConfiguredPath` 接受任意绝对路径，存在 MTP/FTP 远端文件名路径穿越与用户配置路径逃逸 scoped storage 风险。

`TransferManager.verifyTransferredFiles` 与 `ResumeTransferManager.appendFromStream` hash 校验失败时仍标记 task `Completed` 或返回 true，损坏文件进入导入历史。`TransferIntegrityException` 在 `TransferExceptions.kt` 已定义但从未被抛。

## 决策

### Backup
- **D1**：`importBackup` 仅接受 `backupVersion == currentVersion(10)`，否则返回 `BackupResult.IncompatibleVersion`，移除「读 db 写入」路径上的兼容降级假定
- **D2**：导入入口先校验 `validation.fileSize > MAX_BACKUP_SIZE(100MB)` 直接拒绝；`validateBackup.fileSize` 从 `ContentResolver.openInputStream.available()` 改为 `openFileDescriptor.statSize`
- **D3**：`BackupManager` 加 `Mutex`，`exportBackup` / `importBackup` 顶层 `mutex.withLock { ... }`，仅防 backup 内部并发。DAO Flow 与 db.close 间的细粒度同步不在本范围

### FileSaveHelper
- `buildDestinationFile` 写入前强制 `sanitizeFileName(fileName)`，拦截远端 `../`、控制字符、保留名
- `resolveConfiguredPath` 对绝对路径配置做 `canonicalFile.startsWith(ExternalStorageRoot) || startsWith("/storage/")` 校验，越界回退 `DEFAULT_RELATIVE_SAVE_PATH`

### TransferManager / ResumeTransferManager
- `verifyTransferredFiles` 失败时 `executeTransferTask` 不再 `task.status = Completed` 并仅附 `verificationStatus`，改为 `TransferStatus.Failed(localizeTransferError(reason, language), progress)` 并 `return`，损坏文件不会进入导入历史
- `resumeFromStream` hash 计算异常或 `finalBytes > totalBytes` 截断失败时抛 `TransferIntegrityException`；`transferWithRetry` 识别该异常类型后**不再 retry**（重试只会重新写同样损坏字节），直接 `taskDao.updateStatus(failed)`
- `progressMap` 改 `ConcurrentHashMap`，`lastDbUpdateTime` 加 `@Volatile`

### UsbMtpClient
- 7 处 `try { mtpDevice.open(connection) ... } finally { mtpDevice.close() }` 全部补 `connection.close()`，避免长会话浏览累积 USB file descriptor

## 后果
✅ 数据库单向迁移得到保证；OOW 类导出导入崩溃消除；USB fd 泄漏消除；hash 校验失败显式化为 UI 错误
⚠️ 旧版本（< v10）备份文件**不再能导入**——若有用户持有 v5/v8/v9 时期备份需恢复，应另行提供版本迁移工具，本轮不实现
⚠️ 写入绝对路径 `..file` 之外的目录（如 `/data/data/...`）现被回退到默认相对路径，用户若曾依赖自定义绝对路径需重新走 SAF `content://`，已在 README「保存目录」说明
⚠️ `Validation` 失败但 size 已返回的极端构造文件，仍可能在小尺寸内通过；不在暴力防御目标范围

## 备选方案

1. **fallbackToDestructiveMigration**：另案审查指 v1-v4 Migration 缺失会让旧安装崩溃；启用破坏式迁移可自愈但等同丢数据。**未采纳**——项目从未以 v1-v4 发布历史版本（5.json 已是初始发布 schema），不存在该路径用户
2. **为 BackupManager 引入单独的 schema 版本升级管线**：允许旧备份走自身 migration → new db。**未采纳**——涉及完整 schema 重建，本轮超出最小改动；推至后续提案
3. **DAO 与 db.close 的全局互斥**：Backup 期间暂停所有 DAO Flow 收集。**未采纳**——需要改 PixGoDatabase 调用面，改 db.open/close 与 Flow 调度，超出本轮范围

## 相关
- [ADR-0002](ADR-0002-room-migration-schema-assets.md) Room schema 资产策略
- [CLAUDE.md](../../CLAUDE.md) 单向迁移与变更归档约束
- [CHANGELOG.md](../../CHANGELOG.md)「未发布」段
