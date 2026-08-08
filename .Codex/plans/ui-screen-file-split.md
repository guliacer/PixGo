# UI 屏幕文件拆分方案

## 问题

HomeScreen.kt 当前 1275 行,包含主屏幕、USB 接入对话框、状态栏、连接面板、传输历史入口、FTP 接收卡片等多个职责。文件过大导致:
- 单次修改需要滚动定位,影响开发效率
- Compose 预览难以隔离测试
- 违反 R09 模块职责固定目录规范(页面私有组件可留在 screens 文件,但跨屏复用组件应进 components)

## 影响范围

- `app/src/main/java/com/pixgo/app/ui/screens/HomeScreen.kt`(主文件)
- `app/src/main/java/com/pixgo/app/ui/components/`(新增拆分组件)
- 所有引用 HomeScreen 内私有组件的测试(当前无测试,无阻塞)

## 方案

### 拆分策略

按职责将 HomeScreen.kt 拆分为以下文件,**保持同一 package**,不改变公开 API:

| 拆分目标文件 | 职责 | 预估行数 |
|---|---|---|
| `HomeScreen.kt` | 主 Composable + 顶层布局 | ~300 |
| `HomeHeaderBar.kt` | Header logo / 权限检查 / 教程 / 设置按钮 | ~120 |
| `HomeConnectedPanel.kt` | 已连接相机面板 + 相机照片入口 | ~150 |
| `HomeUsbAccessDialog.kt` | USB 接入权限对话框 | ~100 |
| `HomeStatusBar.kt` | 状态栏 + dismiss | ~120 |
| `HomeFtpReceiveCard.kt` | FTP 接收卡片 + 传输历史入口 | ~180 |
| `HomeActionButtons.kt` | `homeActionButtonColors` + 按钮样式 helper | ~80 |

### 拆分原则

1. **不改变行为**:纯文件移动 + 可见性调整(private → internal 同 package)
2. **不改变 API**:HomeScreen 公开签名不变
3. **按 R20 规则**:仅 HomeScreen 使用的组件留在 `ui/screens/`;若被 2+ Screen 使用才进 `ui/components/`
4. **testTag 不变**:所有 `PixGoTestTags` 引用保持原值

## 完成标准

- [ ] HomeScreen.kt 行数 < 350
- [ ] 每个拆分文件单一职责,行数 < 200
- [ ] `./gradlew compileDebugKotlin` 通过
- [ ] `./gradlew lintDebug` 无新增警告
- [ ] 所有 testTag 引用不变
- [ ] 真机验证:Home 页面布局、USB 接入、FTP 接收、状态栏功能正常

## 风险

- 拆分过程中可能遗漏 internal 可见性导致编译失败 → 拆分后立即编译验证
- Compose 预览可能因依赖移动而失效 → 拆分时同步迁移预览函数

## 后续扩展

拆分完成后,可对 SettingsScreen.kt(144 处 i18n 引用,文件同样过大)执行相同策略。
