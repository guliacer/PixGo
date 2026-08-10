# PixGo 发布前真机回归清单

> 本文件不是 ADR，而是发布前**人工真机抽检清单**。基线条目对应 V1.0.0（[CHANGELOG V1.0.0 - 2026-07-27] / [ADR-0005](decisions/ADR-0005-backup-single-direction-and-integrity.md)）；V1.0.1 额外对照 [CHANGELOG V1.0.1 - 2026-08-10] 与 [ADR-0006](decisions/ADR-0006-manage-external-storage-permission.md)。确认真机行为，不在模拟器上判定。

**当前适用版本**：`versionName = 1.0.1`、`versionCode = 2`（`app/build.gradle.kts`）
**APK 输入**：`app/build/outputs/apk/release/app-release-unsigned.apk`（11M，调试签名版等同；签名 APK 需配置 keystore）

---

## 抽检设备矩阵

| 类别 | 设备 | 必做？ | 重点回归域 |
|------|------|--------|------------|
| Sony ILCE | ILCE-7C | ✅ 必做 | 缩略图方向 + 性能、断点续传、Path traversal |
| DJI Mavic/Mini/御系列 | 选一个机身或遥控器 | ✅ 必做 | 多存储优先 SD、partial object 稳定性、批量传输性能 |
| 安卓宿主 | Android 10+ / min SDK 29 兼容一档 | ✅ 必做 | scoped storage 路径回退、Backup 导入导出、权限 |
| FTP 推送 | 同宿主或第二台手机 | ⚠ 推荐做 | 日志脱敏、密码强度、断网恢复 |

设备量不足时：Sony ILCE + 安卓宿主 FTP 接收为一档最小集，DJI 项次轮回归。

---

## R1. 安全 / 数据完整性（ADR-0005 § Backup · FileSaveHelper · TransferManager）

- [ ] **R1.1** 备份导入「跨版本降级」被拒
  - 步骤：设置 → 备份 → 导入一个 v5/v8/v9 时期 `.gpbackup`（如无历史样本，跳过并由 ADR-0005 取证）
  - 期望：UI 显示 `BackupResult.IncompatibleVersion` 错误文案，不覆盖现有 v10 数据库
  - 失败迹象：静默成功 / 数据库被旧 schema 覆盖（重大回归，不发布）

- [ ] **R1.2** 大备份文件 OOM 防御
  - 步骤：构造 ≥ 100MB 的伪造 `.gpbackup`（`truncate -s 105M fake.gpbackup` 或 `dd`）
  - 期望：导入前客户端拒绝，文件大小提示来自 `openFileDescriptor.statSize`，无 `readBytes()` OOM 崩溃

- [ ] **R1.3** Backup 并发安全
  - 步骤：触发 export 后立刻**再点一次** export / 触发 import
  - 期望：第二次点击等锁，不出现 `IllegalStateException` 崩溃（`PixGoDatabase.close()` 二次关闭已消除）

- [ ] **R1.4** Path traversal 写拦截
  - 步骤：FTP 客户端推一个名为 `../escape.jpg` 的文件（MTP 路径同理）
  - 期望：文件被 `sanitizeFileName` 处理后落到默认保存目录下，无路径穿越；日志里可见 sanitize 后的新文件名

- [ ] **R1.5** 绝对路径配置越界回退
  - 步骤：设置一个 `savePath = /data/data/com.pixgo.app/files` 之类的越界绝对路径，然后传输 1 张照片
  - 期望：自动回退到默认相对子路径 `PixGo/`，写入不报错；不写出 scoped storage 之外

---

## R2. ResumeTransferManager 数据完整性（ADR-0005 § ResumeTransferManager）

- [ ] **R2.1** 断点续传首字节对齐（transferred=0 截断）
  - 步骤：Sony 相机开始传输大文件 → 在前 30% 处断 USB / 杀 app → 重新进入并触发恢复
  - 期望：恢复时 `setLength(0)` 截断旧尾段，最终文件 hash 与原文件一致；恢复后 `progressMap` 增量正确刷新，无 `ConcurrentModificationException`

- [ ] **R2.2** 尾段越界回截
  - 步骤：构造一种续传后写出 `finalBytes > totalBytes` 的情形（如手动改 task 的 totalBytes 已过但 RAF 还在写）
  - 期望：`setLength(totalBytes)` 把尾段清回，文件 hash 与原一致；task 状态 `Failed(TransferIntegrityException)` 而非静默 `return true`

- [ ] **R2.3** hash 异常不再静默成功
  - 步骤：找出一个能让 hash 计算抛异常的边界（如读源 IO 失败），观察 task 状态
  - 期望：UI 展示本地化错误（不再仅 `verificationStatus`），task 不出现在导入历史里

---

## R3. UsbDeviceConnection fd 泄漏（ADR-0005 § UsbMtpClient）

- [ ] **R3.1** 长会话浏览 fd 不累积
  - 步骤：USB 连接 Sony → 反复滚动浏览 200+ 张缩略图连续 5 分钟，期间反复进出 PhotoViewer
  - 期望：`adb shell ls -l /proc/<pid>/fd | wc -l` 在浏览前后大致稳定（每张不再重开连接）；无「too many open files」日志

- [ ] **R3.2** 失败路径补关连接
  - 步骤：传输过程中途拔 USB / 模拟 MTP 错误
  - 期望：`finally` 同时关 `mtpDevice` 与 `connection`；后续重连不卡，fd 数不爬升

---

## R4. Sony 缩略图优化（[ADR-0004](decisions/ADR-0004-sony-usb-thumbnail-getpartialobject.md)）

- [ ] **R4.1** 单张缩略图时延
  - 步骤：清缓存后 Sony ILCE-7C 首次查看，统计 10 张缩略图加载耗时中位数
  - 期望：≈190ms/张（旧脏路径 ~360ms），10 张 ≤ 2.5s
  - 失败迹象：单张 ≥ 300ms 或每张都伴随「reopening connection」类日志

- [ ] **R4.2** EXIF 方向正确
  - 步骤：拍一组竖拍照片，导入浏览
  - 期望：缩略图与主图方向一致；不出现「竖拍缩略图横躺」的旧 bug

---

## R5. DJI 兼容与传输性能（CHANGELOG V1.0.0 § 性能 / 新增）

- [ ] **R5.1** 多存储优先 SD
  - 步骤：DJI 设备同时有内部存储 + SD 卡插入
  - 期望：浏览默认显示 SD 卡内容；切换 Dropdown 能切回内部

- [ ] **R5.2** 批量传输提速
  - 步骤：选中 ≥ 50 个文件批量传输
  - 期望：相对旧实现 10–30% 提速；传输 UI 速度 + 剩余时间正常刷新

- [ ] **R5.3** 遥控器识别
  - 步骤：连接 DJI RC Pro / RC / Smart Controller
  - 期望：设备类型在 UI 自动显示，无需手动配置

---

## R6. FTP 推送接收（CHANGELOG V1.0.0 § 安全）

- [ ] **R6.1** 日志脱敏
  - 步骤：应用内日志查看页 / `adb logcat` 观察接收过程中的 username
  - 期望：username 经 `maskForLog()` 处理（仅首尾字符可见），password 字段被 `maskPassword()` 掩盖；不出现明文

- [ ] **R6.2** 密码强度提示
  - 步骤：FTP 接收页设置一个弱密码（如 `12345`）
  - 期望：UI 显示强度警告，密码强度辅助函数生效

- [ ] **R6.3** release 构建日志剥离
  - 步骤：安装 unsigned release APK，触发各种动作后看 logcat
  - 期望：`Log.v/d/i` 被剥离；只可见 `Log.w/e`；落盘 `app.log` 仍按级别完整保留

---

## R7. 浏览失败 UI 反馈（CHANGELOG V1.0.0 § 修复）

- [ ] **R7.1** 浏览失败显式化
  - 步骤：Sony 相机传输中断 / SD 卡拔出场景下打开浏览
  - 期望：UI 显示 `BrowseErrorState` + 重试按钮，不出现「空列表」混淆

- [ ] **R7.2** Home 失败反馈
  - 步骤：未授权 USB 模式或断网下触发 `discoverCameras` / `connectCamera`
  - 期望：UI 进入 `ConnectionState.Error`，技术细节进日志而非 toast 直接拼 `e.message`

---

## R8. 版本事实链与发布包形态（CLAUDE.md §7 · AGENTS R34 / R34.1）

- [ ] **R8.1** 应用内 About 页面显示 `1.0.1`
- [ ] **R8.2** CHANGELOG 当前发布段 = `[V1.0.1] - 2026-08-10`（其下保留 V1.0.0 历史）
- [ ] **R8.3** `pre-release-check.sh` 关键项全通过（允许仅 git tag / 重命名警告；**第 8 项包装门禁 0 error**）
- [ ] **R8.4** 上传前文件名为 `pixgo-1.0.1.apk`（由 `assembleRelease` 产物复制/重命名，非 Gradle 默认名亦可）
- [ ] **R8.5** **禁止 debug 包上架**（V1.0.1 曾误传 ~44MB debug，已纠正）
  - 产物路径必须在 `app/build/outputs/apk/release/`，不得来自 `.../debug/`
  - 文件名/路径不得含 `debug`（含 `app-debug.apk`）
  - `app/build.gradle.kts` 的 `release`：`isMinifyEnabled = true` 且 `isShrinkResources = true`
  - 体积：minify 基线约 7–9MB；**> 20MB → 不发布**；> 15MB 警告并复核是否未混淆
  - 自动化：`bash scripts/pre-release-check.sh` 第 8 项 + `bash tests/scripts/r8-version-fact.sh`

---

## 验证完成定义（CLAUDE.md §10 「完成的定义」cerpt）

- ✅ R1–R4 全部通过（含断点续传 + 路径穿越 + fd 泄漏）
- ✅ R5、R6 **至少各一档**通过
- ✅ R7 在抽检机型（≥1 档）上见错误状态
- ✅ R8 全部勾选
- ⚠ 任一 R1.x 失败 → **不发布**，列 issue 后回炉

## 抽检设备历史

| 日期 | 版本 | 设备 | 执行人 | 备注 |
|------|------|------|-------|------|
| 待填 | 1.0.1 | Sony ILCE-7C + ⌷ | ⌷ | R1-R8 + V1.0.1 历史/FTP 项 |
