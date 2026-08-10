# PixGo 项目开发方案

**项目**: PixGo - Android 相机照片快速传输应用  
**版本**: V1.0.1（`versionName = "1.0.1"` / `versionCode = 2`；基线能力见 V1.0.0）  
**创建日期**: 2026-06-17  
**最后更新**: 2026-08-10  
**文档类型**: 项目开发方案 / 功能落实核对

---

## 目录

1. [项目概述](#项目概述)
2. [技术架构](#技术架构)
3. [核心功能与落实状态](#核心功能与落实状态)
4. [已完成工作（按主题）](#已完成工作按主题)
5. [明确不做 / 未纳入 V1.0.0](#明确不做--未纳入-v100)
6. [技术债务与后续可选优化](#技术债务与后续可选优化)
7. [性能指标](#性能指标)
8. [部署与发布](#部署与发布)

---

## 项目概述

### 产品定位

PixGo 专注**相机 → 手机**的导入流程：

- USB 直连（MTP / Mass Storage）
- FTP 接收（相机 WiFi 推送）
- 多品牌 / 多格式浏览与传输
- 增量导入、断点续传、历史与备份

### 目标用户

- 专业摄影师：外拍预览与备份
- 视频工作者：大文件导入
- 无人机用户：DJI 设备导入
- 摄影爱好者：日常管理

### 核心价值

1. **快**：USB 高速路径 + Sony GetPartialObject 缩略图
2. **稳**：断点续传、错误恢复、连接诊断
3. **全**：主流品牌与 RAW/视频扩展
4. **简**：插上识别，FTP 以应用内显示参数为准

---

## 技术架构

### 技术栈（以 Gradle 为准）

| 类别 | 技术 | 说明 |
|------|------|------|
| 语言 | Kotlin 2.1.20 | `app/build.gradle.kts` / `libs.versions.toml` |
| UI | Jetpack Compose BOM 2025.05.01 | Material 3 |
| DI | Hilt | |
| 异步 | Coroutines + Flow | |
| DB | Room 10 schema | `PixGoDatabase` version = 10, exportSchema |
| USB | libaums + 自研 MtpRawTransport | MTP / Mass Storage |
| FTP | Apache FTP Server 1.2.0 | 嵌入式接收 |
| 安全 | Android Keystore | FTP 密码等 |
| SDK | compile/target 36 · min 29 | |

### 架构模式

**MVVM + Clean Architecture**

```
UI (Compose Screens)
  → ViewModel
    → core/ (connection · transfer · file · security · backup · logging)
      → Room / DataStore / USB / FTP
```

### 目录结构（当前）

```
app/src/main/java/com/pixgo/app/
├── core/
│   ├── connection/          # ConnectionManager, 诊断, USB, 电池优化指引
│   │   └── usb/             # UsbMtpClient, MtpRawTransport, MassStorage
│   ├── transfer/            # TransferManager, Queue, FTP, 断点/恢复/增量
│   ├── file/                # FileManager, PhotoPreviewLoader, RawPreviewLoader
│   ├── security/            # KeyStoreManager, FtpCredentialManager, EncryptionManager
│   ├── backup/              # BackupManager
│   ├── logging/             # AppLogger, LogMasking
│   ├── data/                # SettingsRepository 等
│   ├── network/ permission/ power/
├── ui/screens/ components/ theme/ localization/ navigation/
├── viewmodel/
├── data/                    # Room (PixGoDatabase v10)
├── di/
├── service/                 # TransferService, FtpTransferService
└── MainActivity.kt

docs/decisions/              # ADR-0001 … ADR-0004
```

说明：`app/src/test` / `app/src/androidTest` 已按产品决策移除；质量以真机验证与 lint 为主。

---

## 核心功能与落实状态

| 功能 | 状态 | 主要落点 |
|------|------|----------|
| USB MTP 浏览/传输 | ✅ | `UsbMtpClient`, `FileBrowser*`, `Transfer*` |
| USB Mass Storage | ✅ | `UsbMassStorageClient` |
| FTP 接收 | ✅ | `FtpServer`, `FtpSessionManager`, `FtpConnect*` |
| 增量导入 | ✅ | `IncrementalImportManager`, 智能选新 |
| 断点续传 / 队列 | ✅ | `ResumeTransferManager`, `TransferQueue`, `TransferOrchestrator` |
| 缩略图预览 | ✅ | `PhotoPreviewLoader`, ViewModel 请求路径 |
| Sony 缩略图路径 | ✅ | GetPartialObject（ADR-0004），方向正确 |
| 按字节 LRU 缩略图缓存 | ✅ | `BoundedThumbnailCache`（16MB + 32MB） |
| DJI 识别与多存储 | ✅ | `UsbMtpClient` DJI 分支 |
| 扩展 RAW/视频格式 | ✅ | `FileManager` / FTP 扩展名 |
| 传输速度/剩余时间 UI | ✅ | `TransferScreen` speed / remainingTime |
| 全选/反选/仅新文件 | ✅ | `FileBrowserViewModel` |
| FTP Keystore 密码 | ✅ | `FtpCredentialManager`, ADR-0001 |
| 密码强度提示 | ✅ | `FtpConnectScreen` / `validatePassword` |
| 日志脱敏 | ✅ | `LogMasking`, FTP 日志 |
| Room schema 导出/迁移资产 | ✅ | DB v10, ADR-0002 |
| 设置备份导入导出 | ✅ | `BackupManager` |
| 连接诊断/故障排查 | ✅ | `ConnectionTroubleshooter*`, USB 诊断 |
| 照片/视频预览 | ✅ | `PhotoViewer*`, `RawPreviewLoader`, `VideoPreviewScreen` |
| 多语言（中/英/日） | ✅ | `AppStrings`, `values*` |
| 传输历史 | ✅ | `TransferHistory*` |
| 前台服务通知 | ✅ | `TransferService`, `FtpTransferService` |
| 云同步 / 重度修图 / 社交分享 | ❌ 不做 | 产品边界 |

---

## 已完成工作（按主题）

### A. 基线产品能力（V1.0.0）

- [x] USB MTP 连接与文件浏览
- [x] FTP 嵌入式接收
- [x] 基础/网格浏览与筛选排序
- [x] 文件传输队列与历史
- [x] 多品牌识别与格式扩展（含 DJI LRF/LRV）
- [x] 设置、权限、引导、反馈入口

### B. 性能与兼容

- [x] 缩略图有界缓存（按字节，防 OOM）
- [x] 预取/首屏可见优先策略（FileBrowserViewModel）
- [x] Sony：GetPartialObject 干净读头 + EXIF 方向（ADR-0004）
- [x] DJI：设备/遥控器识别、存储优先、partial 策略
- [x] RAW 嵌入预览路径（`RawPreviewLoader` / 设置项优先 RAW 预览）

### C. 安全与隐私（原路线图 P0）

- [x] FTP 密码 Keystore 保护存储（ADR-0001）
- [x] 旧明文 `ftp_password` 读取迁移
- [x] 文档/UI 不再写死弱凭据；以应用内显示为准
- [x] 密码强度展示/校验辅助
- [x] 日志脱敏（用户名/密码掩码）
- [x] release 剥离 `Log.v/d/i`（保留 w/e）

### D. 数据与备份（原路线图 P1）

- [x] Room 当前 schema version = 10，exportSchema
- [x] 迁移/schema 资产策略（ADR-0002）
- [x] 备份导出/导入（`BackupManager` + 设置页）

### E. 体验与可运维

- [x] 传输进度、速度、剩余时间
- [x] 浏览失败 / 连接失败 UI 反馈（非静默空列表）
- [x] 连接诊断与故障排查页
- [x] 电池优化/后台保活指引
- [x] 应用内日志查看
- [x] 错误文案本地化，避免直接暴露 `e.message`

### F. 工程与文档

- [x] 版本号统一为 1.0.0（Gradle + README/CLAUDE/AGENTS/CHANGELOG 当前版本说明）
- [x] ADR 归档（0001–0004）
- [x] API 端点审计文档、测试组织说明（历史）
- [x] 根目录调试产物清理；`.gitignore` 忽略 dump

---

## 明确不做 / 未纳入 V1.0.0

按产品边界，下列**不作为完成项**，也不排期为必须交付：

| 项 | 说明 |
|----|------|
| 云存储（Drive/Dropbox 等） | 超出「相机到手机」范围 |
| 重度修图 / AI | 非传输产品 |
| 社交分享集成 | 隐私优先 |
| WebDAV / 多端同步 | 未立项 |
| 单元/仪器化测试套件 | 已按决策移除源码树；后续若恢复另立任务 |
| Firebase Crashlytics / 完整 CI | 可选工程增强，非功能完成条件 |

原路线图中「P2 批量操作」「P1 传输速度监控」「P2 RAW 预览」的**导入向能力已落实**（全选/反选/仅新文件、速度 UI、嵌入预览）。「简单曝光/白平衡编辑」仍属不做范围。

---

## 技术债务与后续可选优化

以下为**非阻塞**可选项，不阻塞 V1.0.0 功能完成认定：

| 优先级 | 项 | 说明 |
|--------|----|------|
| 中 | 缩略图磁盘缓存 | 重启后命中率；内存路径已有界 |
| 中 | 统一错误/分析上报 | 已有本地化与日志；可加 Crashlytics |
| 低 | CI（lint + assemble） | 文档有示例 workflow，仓库侧可选启用 |
| 低 | UsbMtpClient 再拆分 | 体量大，渐进重构即可 |
| 低 | 启动时间进一步压测 | 按需真机 profiling |

---

## 性能指标

### 基线（V1.0.0，含 Sony 路径实测）

| 指标 | 现状 | 备注 |
|------|------|------|
| USB 连接 | 约 2–3 s | 视设备/授权 |
| 缩略图（Sony 可见格） | 约 ~190 ms/张 | GetPartialObject；较旧脏路径 ~360 ms |
| 缩略图方向 | 正确 | 主图 EXIF orientation |
| MTP 缓存预算 | 缩略图 16MB + partial 32MB | 防 OOM |
| 传输速度 UI | 有 | 速度 + 剩余时间 |
| 版本 | 1.0.1 / code 2 | `app/build.gradle.kts` |

真机验证以 ILCE-7C 等设备日志与 ADR-0004 为准。

---

## 部署与发布

### 构建

```bash
./gradlew assembleDebug
./gradlew assembleRelease   # 需签名配置
./gradlew lint
```

### 发布核对（V1.0.1）

- [x] `versionName` / `versionCode` = 1.0.1 / 2
- [x] README / CHANGELOG 当前版本说明一致
- [x] 核心功能源码存在且可编译（`assembleDebug` 已通过）
- [ ] Git tag `v1.0.1`（发布时打）
- [ ] GitHub Release + APK（发布时）
- [ ] 多机型抽检 USB + FTP（发布前建议）

### 故障排查摘要

| 现象 | 处理 |
|------|------|
| USB 连不上 | 模式 PC Remote/MTP/PTP；数据线上；系统授权 |
| Sony 缩略图慢/歪 | 确认走 GetPartialObject；见 ADR-0004 |
| FTP 登不上 | 以应用内 IP/端口/用户/密码为准；同网 |
| 空间不足 | 设置保存路径；清理缓存 |

---

## 总结：V1.0.0 功能完成认定

对照本文件与仓库实现：

1. **产品承诺的导入链路**（USB / FTP / 浏览 / 传输 / 历史 / 设置）均已有对应模块与界面。  
2. **原路线图 P0/P1 安全与备份、迁移资产**已落地。  
3. **性能关键项**（缓存字节预算、Sony 缩略图路径、DJI 兼容）已落地并有 ADR/CHANGELOG 记录。  
4. **云同步、重度修图、社交、WebDAV** 明确不在范围。  
5. **版本号**已统一为 1.0.0。

因此：**V1.0.0 范围内功能视为已落实**；剩余项仅为可选工程增强与发布操作（tag/Release/多机抽检）。

---

**维护者**: PixGo Team  
**关联**: [CHANGELOG.md](CHANGELOG.md) · [README.md](README.md) · [docs/decisions/](docs/decisions/) · [CLAUDE.md](CLAUDE.md)
