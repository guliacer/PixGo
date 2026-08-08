# 大文件拆分方案 (UsbMtpClient / PhotoViewerScreen / PhotoPreviewLoader)

## 问题

三个核心文件行数过大，影响维护效率与代码导航：

| 文件 | 路径 | 行数 |
|---|---|---|
| UsbMtpClient.kt | `app/src/main/java/com/pixgo/app/core/connection/usb/UsbMtpClient.kt` | 3918 |
| PhotoViewerScreen.kt | `app/src/main/java/com/pixgo/app/ui/screens/PhotoViewerScreen.kt` | 1855 |
| PhotoPreviewLoader.kt | `app/src/main/java/com/pixgo/app/core/file/PhotoPreviewLoader.kt` | 1798 |

具体问题：
- 单文件混合多职责，修改时需大量滚动定位
- Compose 预览/测试难以隔离
- 违反 R09 模块职责固定目录规范

## 影响范围

- `app/src/main/java/com/pixgo/app/core/connection/usb/`（新增拆分文件）
- `app/src/main/java/com/pixgo/app/ui/screens/`（新增拆分文件）
- `app/src/main/java/com/pixgo/app/core/file/`（新增拆分文件）
- 当前无测试文件（已删除），无测试阻塞

## 拆分策略总览

三个文件性质不同，采用不同策略：

| 文件 | 性质 | 策略 | 风险 |
|---|---|---|---|
| PhotoViewerScreen | 全部顶层 Composable | 纯文件移动（同 HomeScreen 模式） | 低 |
| UsbMtpClient | 单一大类 + 顶层 helper | 顶层 helper 移出 + 内部类外移；类本体保留后续方案 | 中 |
| PhotoPreviewLoader | 单一大类 + 顶层 helper + data class | 顶层 helper 与 data class 移出；类本体保留后续方案 | 中 |

**关键约束**：
- 类方法拆分需将 `private` → `internal` 并改为扩展函数，属于较大可见性变更，本方案不实施
- 类本体进一步拆分（提取协作类）属于架构变更（R04），需单独 ADR/方案
- 本方案仅做"纯文件移动 + 可见性调整(private → internal 同 package)"，与 HomeScreen 拆分保持一致

---

## 方案 A：PhotoViewerScreen.kt 拆分（纯文件移动）

所有函数均为顶层 Composable，可自由移动到同 package 文件。

### 拆分目标

| 拆分目标文件 | 职责 | 预估行数 |
|---|---|---|
| `PhotoViewerScreen.kt` | 主 Composable + ViewerPage + 缓存 helper | ~450 |
| `PhotoViewerOverlays.kt` | TopOverlay / BottomOverlay / StackedTopOverlay / StackedBottomOverlay / UsbBottomOverlay | ~600 |
| `PhotoViewerDialogs.kt` | PhotoInfoDialog / InfoLine / FlipOptionsPopup / FlipMenuOption | ~200 |
| `PhotoViewerComponents.kt` | OverlayActionButton / StarRatingRow / ThumbnailChip / UsbActionButton / PreviewErrorPanel / EmptyViewerState | ~400 |
| `PhotoViewerUtils.kt` | formatMetaLine / formatUsbOriginalLine / localizedDisplayName / toReadableDate / resolvePhotoViewerDisplayRotation / shouldAutoRotateLandscapeForLargePreview / normalizeDegrees / isQuarterTurn / usesCameraActionOverlay / shouldAutoRotateTransferredHistoryImage / isLikelyLocalFilePath / findActivity | ~200 |

### 拆分原则
1. 不改变行为：纯文件移动
2. 不改变 API：`PhotoViewerScreen` 公开签名不变
3. 按 R20：仅 PhotoViewerScreen 使用的组件留 `ui/screens/`；若被 2+ Screen 使用才进 `ui/components/`
4. testTag 引用不变
5. private 可见性保持（同 package 内可直接引用）

---

## 方案 B：UsbMtpClient.kt 拆分（仅顶层 helper + 内部类外移）

类本体（3918 行中的 ~3400 行）保留，仅移出顶层声明与内部类。

### 拆分目标

| 拆分目标文件 | 内容 | 预估行数 |
|---|---|---|
| `UsbMtpClient.kt` | 主类（保留所有类方法与 companion） | ~3400 |
| `UsbMtpHelpers.kt` | 顶层函数：buildMtpVirtualPath / parseMtpObjectHandle / buildUsbPtpVirtualPath / parseUsbPtpObjectHandle / mergeUsbBrowseFiles / usbBrowseFileKeys / normalizeMtpTimestamp / parseMtpDateTimeToMillis / isSupportedUsbMediaName / hasAnyRealUsbFileName / isPlaceholderUsbFileName / buildDisplayDirectory / mtpBrowseDirectoryPriority / mtpBrowseDirectoryDateKey / sanitizeMtpPathSegment / safeMtpObjectName / safeRawMtpObjectName / resolveMtpMediaFileName / resolvePtpMediaFileName / buildMtpDeviceKey / resolveMtpMediaExtension / inferMtpMediaExtension / resolveZeroOffsetPartialCache / shouldReplacePartialObjectCache / shouldUseFullObjectPartialFallback / PLACEHOLDER_USB_FILE_NAME | ~450 |
| `UsbMtpTypes.kt` | 顶层 data class：MtpHandleCandidate / MtpFastBrowseResult | ~10 |
| `UsbMtpThumbnailCache.kt` | 内部类 BoundedThumbnailCache 外移为 internal class | ~90 |

### 效果
- 主文件 3918 → ~3400 行（减少 ~520 行）
- 顶层 helper 集中在 `UsbMtpHelpers.kt`，便于检索
- `BoundedThumbnailCache` 独立可见，便于后续单元测试

### 后续（不在本方案内）
类本体进一步拆分需评估以下协作类提取方案（属于架构变更，需单独 ADR）：
- `UsbMtpBrowser`：browseFiles / collectMtpFiles* / browseFilesDirect* 等
- `UsbMtpFileReader`：readFile / readPartialObject / readThumbnail / downloadFile 等
- `UsbMtpDocumentsProvider`：browseFilesViaDocumentsProvider / browseTree / queryRoots 等
- `UsbMtpDeviceRegistry`：deviceLockMap / rawTransportPool / cacheByDevice 等共享状态

---

## 方案 C：PhotoPreviewLoader.kt 拆分（仅顶层 helper + data class 外移）

类本体（1798 行中的 ~1720 行）保留，仅移出顶层声明。

### 拆分目标

| 拆分目标文件 | 内容 | 预估行数 |
|---|---|---|
| `PhotoPreviewLoader.kt` | 主类（保留所有类方法与 companion） | ~1720 |
| `PhotoPreviewTypes.kt` | data class：PhotoMetadata / PhotoPreviewResult | ~30 |
| `PhotoPreviewExtensions.kt` | 顶层扩展函数：Bitmap.applyExifOrientation / Int.hasExifTransform / Int.swapsAxes | ~60 |

### 效果
- 主文件 1798 → ~1720 行（减少 ~80 行）
- data class 独立，便于其他模块引用（避免引入整个 PhotoPreviewLoader 依赖）

### 后续（不在本方案内）
类本体进一步拆分需评估以下协作类提取方案（属于架构变更，需单独 ADR）：
- `ThumbnailMemoryCache`：memoryCache / entrySizes / putToMemoryCache / evictMemoryCache / clearMemoryCache / memoryCacheKey
- `ThumbnailDiskCache`：loadCachedThumbnail / cacheThumbnail / thumbnailCacheFile / thumbnailCacheIdentityPath / enforceThumbnailCacheBudget
- `UsbThumbnailLoader`：loadUsbThumbnailWithFallback / loadUsbThumbnailFallback / loadNativeUsbThumbnail / loadExifThumbnailFromPartialRead 等
- `VideoThumbnailLoader`：loadVideoThumbnail / extractVideoFrame x2
- `PhotoMetadataReader`：readMetadata / readLocalMetadata / fallbackMetadata / parseExifDate / formatFocalLength

---

## 实施顺序

1. **PhotoViewerScreen 拆分**（方案 A，纯文件移动，风险最低）
2. **UsbMtpClient 顶层 helper 移出**（方案 B）
3. **PhotoPreviewLoader 顶层 helper 移出**（方案 C）

每步完成后立即编译验证。

## 完成标准

- [ ] PhotoViewerScreen.kt 行数 < 500
- [ ] PhotoViewerScreen 拆分文件每个单一职责，行数 < 700
- [ ] UsbMtpClient.kt 顶层 helper 与 data class 移出，主文件减少 ~500 行
- [ ] PhotoPreviewLoader.kt data class 与扩展函数移出，主文件减少 ~80 行
- [ ] `./gradlew compileDebugKotlin` 通过
- [ ] `./gradlew lintDebug` 无新增警告
- [ ] 所有 testTag 引用不变
- [ ] 所有公开 API 签名不变
- [ ] 真机验证：照片浏览、USB 浏览、缩略图加载、FTP 传输功能正常（若设备可用）

## 风险

- **PhotoViewerScreen**：拆分过程中可能遗漏 import 导致编译失败 → 拆分后立即编译验证
- **UsbMtpClient**：`BoundedThumbnailCache` 从 inner class 改为 top-level internal class 时，需调整对 UsbMtpClient 私有字段的引用 → 保持其无外部依赖，仅移动类定义
- **PhotoPreviewLoader**：data class 移出后，其他文件可能直接 import `PhotoMetadata` → 全局搜索确认引用点并更新 import

## 不做的事

- 不拆分类方法为扩展函数（可见性变更过大，风险高）
- 不提取协作类（属于架构变更，需单独 ADR）
- 不改变任何方法的行为
- 不改变公开 API
