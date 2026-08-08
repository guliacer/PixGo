# i18n 治理方案

## 问题

当前项目共 38 个文件、897 处使用 `localizedText` / `resolveText` / `AppLanguage.` 进行国际化处理,但存在以下问题:

1. **文案分散**:大量中/英/日三语文案以硬编码字符串形式散落在 ViewModel、core manager、Screen 中
2. **重复文案**:同一文案在多个文件重复定义(如"传输失败"、"连接中")
3. **违反 R26**:ViewModel 和 core 层仍有硬编码 UI 文案
4. **维护困难**:修改一处文案需要搜索多个文件
5. **缺乏统一文案源**:无单一真相来源管理所有用户可见文案

## 影响范围

- `app/src/main/java/com/pixgo/app/ui/localization/`(文案模型)
- `app/src/main/res/values/strings.xml`(Android string resources)
- 所有 38 个引用 i18n 的文件(viewmodel/、core/、ui/screens/、ui/components/)

## 现状分析

### 文案分布(按文件 i18n 引用数)

| 层 | 文件数 | 引用数 | 典型文件 |
|---|---|---|---|
| ui/screens/ | 14 | ~500 | SettingsScreen(144)、FileBrowserScreen(72)、PhotoViewerScreen(74) |
| core/ | 8 | ~170 | ConnectionTroubleshooter(58)、ConnectionManager(10)、BackupManager(17) |
| viewmodel/ | 6 | ~90 | SettingsViewModel(18)、ConnectionTroubleshootViewModel(21) |
| ui/components/ | 1 | ~28 | CustomThemeDialog(28) |

### 当前机制

- `AppLanguage`:枚举(CHINESE/ENGLISH/JAPANESE)
- `resolveText(language, zh, en, ja)`:内联三语文案
- `localizedText(zh, en, ja)`:Composable 内的便捷调用
- `AppStrings.kt`:部分集中文案(仅 3 处引用)

## 方案

### 阶段 1:建立文案注册表(低风险)

新建 `app/src/main/java/com/pixgo/app/ui/localization/PixGoStrings.kt`,将 `AppStrings.kt` 扩展为完整的文案注册表:

```kotlin
object PixGoStrings {
    // 传输相关
    const val TRANSFER_FAILED = "transfer_failed"
    const val TRANSFER_START = "transfer_start"
    // 连接相关
    const val CONNECTION_IN_PROGRESS = "connection_in_progress"
    // ...
    
    fun resolve(key: String, language: AppLanguage): String = when (language) {
        AppLanguage.CHINESE -> chineseMap[key] ?: key
        AppLanguage.ENGLISH -> englishMap[key] ?: key
        AppLanguage.JAPANESE -> japaneseMap[key] ?: key
    }
}
```

### 阶段 2:迁移 core 层文案(中风险)

将 core manager 中的 `resolveText(...)` 内联文案迁移为 `PixGoStrings.resolve(PixGoStrings.XXX, language)`:
- BackupManager(17 处)
- ConnectionTroubleshooter(58 处)
- ConnectionManager(10 处)
- TransferManager(20 处)

### 阶段 3:迁移 viewmodel 层文案(中风险)

- SettingsViewModel(18 处)
- ConnectionTroubleshootViewModel(21 处)
- PhotoViewerViewModel(18 处)
- HomeViewModel(8 处)

### 阶段 4:迁移 ui/screens 层文案(高风险,量大)

按页面逐个迁移,每个 Screen 独立提交:
- SettingsScreen(144 处)→ 最大,优先单独处理
- 其他 Screen 依次迁移

### 阶段 5:与 Android string resources 对齐(可选)

将 `PixGoStrings` 中的 key 映射到 `strings.xml`,支持系统级语言切换:
```xml
<string name="transfer_failed">传输失败</string>
<string name="transfer_failed" locale="en">Transfer failed</string>
```

## 完成标准

- [ ] `PixGoStrings.kt` 注册表建立,覆盖 core/viewmodel 层全部文案
- [ ] core 层无硬编码中/英/日字符串(R26 合规)
- [ ] viewmodel 层无硬编码中/英/日字符串(R26 合规)
- [ ] `./gradlew compileDebugKotlin` 通过
- [ ] `./gradlew lintDebug` 无新增警告
- [ ] 真机验证:中/英/日三种语言下所有页面文案正确显示
- [ ] 无重复文案定义

## 风险

- 迁移过程中可能遗漏文案导致显示 key 而非翻译 → 每个阶段完成后真机验证
- 阶段 4 工作量大(500+ 处) → 分页面独立提交,降低单次风险
- 与 Android string resources 对齐(阶段 5)可能影响现有 Compose 资源引用 → 作为可选项,不阻塞前 4 阶段

## 不在范围内

- 新增语言支持(如韩语、法语)
- 服务端动态文案下发
- A/B 测试文案切换
