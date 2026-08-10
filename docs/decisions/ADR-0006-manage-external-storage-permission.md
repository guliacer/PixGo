# ADR-0006: MANAGE_EXTERNAL_STORAGE 权限评估

## 状态

已实施 (2026-07-30) — 方案 B 核心实现完成

## 背景

PixGo 当前在 `AndroidManifest.xml` 声明了 `MANAGE_EXTERNAL_STORAGE` 权限:

```xml
<uses-permission
    android:name="android.permission.MANAGE_EXTERNAL_STORAGE"
    tools:ignore="ScopedStorage" />
```

该权限在 `PermissionManager.checkFileManagementPermission()` 中使用(`Environment.isExternalStorageManager()`),用于判断是否拥有全文件管理能力。

### 问题

1. **Google Play 政策风险**:MANAGE_EXTERNAL_STORAGE 受 Google Play 严格限制,需提交审核说明,可能导致应用被拒审或下架
2. **权限过度**:PixGo 核心功能是 USB/FTP 照片传输,仅需媒体文件访问,不需要全文件管理
3. **用户隐私**:该权限允许访问所有外部存储文件,超出用户预期
4. **Android 13+ 已有替代**:API 34+ 使用 `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_VISUAL_USER_SELECTED` 已覆盖媒体访问需求
5. **违反 R14**:权限必须最小化,该权限可能超出 PixGo 核心传输所需

## 决策

### 方案 A:移除 MANAGE_EXTERNAL_STORAGE(推荐)

移除该权限,统一使用细粒度媒体权限:

```xml
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
<uses-permission android:name="android.permission.READ_MEDIA_VISUAL_USER_SELECTED" />
```

**条件**:
- 若 PixGo 仅需读写照片/视频(媒体文件),方案 A 可行
- 若 FTP 保存目录在应用专属存储(`getExternalFilesDir()`),无需 MANAGE_EXTERNAL_STORAGE

**影响**:
- `PermissionManager.checkFileManagementPermission()` 需重构为基于 `READ_MEDIA_*` 判断
- FTP 接收的文件保存路径需确认是否依赖外部存储根目录
- 已通过 `MANAGE_EXTERNAL_STORAGE` 保存的文件仍可访问(权限移除不影响已存数据)

### 方案 B:保留但限制使用范围

保留权限声明,但:
- 仅在 Android 11-12(API 30-32)上请求
- Android 13+ 不请求,改用 `READ_MEDIA_*`
- 在 PermissionScreen 中明确说明权限用途

**影响**:
- 降低 Google Play 审核风险(但仍有风险)
- 用户体验不一致(不同 Android 版本权限流程不同)

### 方案 C:迁移到 Scoped Storage + MediaStore

完全迁移到 Android Scoped Storage 模型:
- 读取相机文件:通过 MediaStore API
- FTP 保存:使用 `getExternalFilesDir()` 或 `MediaStore.Images`
- 不需要任何外部存储权限(除 MediaStore 读取)

**影响**:
- 架构变更较大,需重构文件操作层
- USB MTP 传输可能不受影响(MTP 不依赖存储权限)
- 长期最优,符合 Android 最佳实践

## 后果

### 若采纳方案 A

- **正面**:降低 Google Play 审核风险;权限最小化(R14 合规);用户隐私提升
- **负面**:需确认 FTP 保存路径不依赖外部存储根目录;可能影响旧版 Android(<11)用户
- **迁移**:需重构 `PermissionManager.checkFileManagementPermission()`,PermissionScreen 文案调整

### 若采纳方案 B

- **正面**:渐进式迁移,降低风险
- **负面**:仍有 Google Play 审核风险;代码复杂度增加(版本分支)

### 若采纳方案 C

- **正面**:长期最优;符合 Android 最佳实践;无权限审核风险
- **负面**:架构变更较大(需 plan);可能影响 FTP 文件保存路径;测试成本高

## 备选方案

1. **保持现状**:不评估,继续使用 MANAGE_EXTERNAL_STORAGE — 风险最高,不推荐
2. **使用 SAF(Storage Access Framework)**:用户手动选择目录 — 体验差,不适用于 FTP 自动保存场景

## 条件确认结果(2026-07-30)

1. **FTP 保存路径**:默认保存到 `Environment.getExternalStorageDirectory()/Photo`(即 `/storage/emulated/0/Photo`),**依赖外部存储根目录写入权限**
   - 源码: `FileSaveHelper.resolveConfiguredPath()` → `File(Environment.getExternalStorageDirectory(), DEFAULT_RELATIVE_SAVE_PATH)`
   - `DEFAULT_SAVE_PATH = "Photo"`(相对路径)
2. **USB MTP 传输**:MTP 协议本身不依赖存储权限,但传输的文件保存到上述外部存储路径时仍需权限
3. **结论**:方案 A(直接移除)不可行,会改变用户可见的默认保存路径

## 决策

**采纳方案 B**:保留但限制使用范围

- Android 13+ (API 33+):不请求 `MANAGE_EXTERNAL_STORAGE`,改用 `READ_MEDIA_IMAGES`/`READ_MEDIA_VIDEO`/`READ_MEDIA_VISUAL_USER_SELECTED`
- Android 11-12 (API 30-32):保留 `MANAGE_EXTERNAL_STORAGE`,因 `READ_MEDIA_*` 不可用
- Android 10 及以下:使用 `READ_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE`(已有 `maxSdkVersion=32`)
- 长期目标:规划方案 C(MediaStore 迁移),作为后续 plan

## 实施计划

1. `PermissionManager.checkFileManagementPermission()` 按 Android 版本分支判断
2. `PermissionScreen` 文案说明权限用途
3. Android 13+ 保存路径默认改为 `getExternalFilesDir(Environment.DIRECTORY_PICTURES)/Photo`(应用专属存储,无需权限)
4. 用户可手动配置保存到外部存储(通过 SAF tree URI)
5. 需写 `.Codex/plans/permission-android-13-migration.md` 详细方案

## 实施结果 (2026-07-30)

已完成方案 B 核心实现:

### 1. 权限版本分支 (`PermissionManager.kt`)
- `checkFileManagementPermission()`: Android 13+ 改用 `hasFullMediaAccess()` 判断,不再要求 `MANAGE_EXTERNAL_STORAGE`
- `createManageAllFilesAccessIntent()`: Android 13+ 返回 `null`,不再引导用户授权全文件管理
- Android 11-12 保持原行为 (`isExternalStorageManager()`)

### 2. UI 适配 (`PermissionScreen.kt`)
- 新增 `showFileAccessPermission` 状态字段
- Android 13+ 隐藏"所有文件访问"权限卡片
- Android 11-12 保持显示

### 3. 保存路径权限回退 (`FileSaveHelper.kt`) — 已于 2026-08-10 修正
- 新增 `resolveConfiguredPathWithContext(context, configuredPath)` 静态方法
- 新增 `resolveEffectiveSaveDirectory(configuredPath)` 实例方法
- **原实现问题**: Android 13+ 未持有 `MANAGE_EXTERNAL_STORAGE` 时,把相对路径静默回退到应用专属目录。关闭“自动同步到相册”后,FTP/USB 文件只留在 `Android/data/com.pixgo.app/...`,用户在文件管理器与相册中都找不到。
- **修正**:
  - 最终保存目录映射到公共媒体树（默认 `Pictures/Photo`）,可通过 MediaStore 发现
  - FTP 接收改用应用可写 `ftp-inbox` 收件箱；上传完成后再由 `TransferImportFinalizer` 落到配置的保存目录（rename / copy / MediaStore）
  - 关闭相册同步时**不再**停留在收件箱/staging；开启时仍发布到系统相册
  - SAF tree URI (`content://`) 路径不受影响
- `FtpSessionManager` 展示用户可见保存目录,FTP home 使用收件箱

### 验证
- `.\gradlew compileDebugKotlin` 通过
- `.\gradlew lintDebug` 通过
- 真机验证:未执行,当前未连接 Android 设备

### 后续
- 方案 C (MediaStore 迁移) 作为长期目标,需单独 plan
- Android 13+ 用户体验:默认保存到 `Pictures/Photo`（可发现）;FTP 先入收件箱再落盘;用户仍可通过 SAF 选择任意目录

## 参考

- [Google Play MANAGE_EXTERNAL_STORAGE 政策](https://developer.android.com/training/data-storage/manage-all-files)
- [Android 13 细粒度媒体权限](https://developer.android.com/about/versions/13/behavior-changes-13#granular-media-permissions)
- PixGo AGENTS.md R14:权限必须最小化
