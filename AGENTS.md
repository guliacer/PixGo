# PixGo 项目 AI Coder 规则字典

**项目**: PixGo - Android 相机照片快速传输应用  
**版本事实源**: `W:\PixGo\app\build.gradle.kts`  
**规则文件版本**: 2026-06-17  
**适用工具**: Codex / Claude Code / Cursor / Trae 等 AI 编程代理  

---

## 适用范围

本文件是 PixGo 项目根目录的唯一 AI Coder 规则入口，覆盖 `W:\PixGo` 下的 Android 应用代码、测试、文档、发布与治理流程。后续 AI Coder 必须先读取本文件，再修改 `app/`、`docs/`、`scripts/`、`.Codex/` 或发布相关文件。

---

## 01-人设与开发准则

### R01: AI Coder 必须先读上下文再改代码
**断言**: 修改任意生产代码前，必须读取本文件、相关源码文件、相关测试文件，以及 Gradle 版本目录；若未读取 `W:\PixGo\gradle\libs.versions.toml` 就新增或升级依赖，判定违规。  
**示例**:
```powershell
Get-Content -Raw AGENTS.md
Get-Content -Raw gradle\libs.versions.toml
rg -n "class TransferManager|data class TransferUiState" app\src\main\java
```
**违规特征**: 未查看现有 ViewModel/Repository/DI 写法就新增平行实现；凭记忆填写依赖版本；未读测试就修改核心传输逻辑。

### R02: 变更入口必须按影响面分类
**断言**: Bug 修复、兼容性性能优化、UI 微调、日志/注释、测试补充可直接实施；新增功能/API、架构变更、数据库 schema 修改、安全权限变更、第三方依赖新增或升级、破坏性变更必须先在 `W:\PixGo\.Codex\plans\` 写方案并获得确认。  
**示例**:
```markdown
# .Codex/plans/ftp-keystore-hardening.md

## 问题
FTP 凭据不能以明文或固定弱密码保存。

## 影响
影响 FTP 登录、设置页、DataStore 凭据迁移和安全测试。

## 方案
使用 Android Keystore 包装密钥，DataStore 仅保存加密后的凭据。

## 完成标准
- `./gradlew test` 通过
- `FtpCredentialManagerTest` 覆盖迁移和重启恢复
```
**违规特征**: 直接改 Room schema 但未写 migration 方案；直接新增 WebDAV/云同步功能；直接引入 OkHttp/Retrofit 等新依赖。

### R03: 输出必须可验证而不是只给建议
**断言**: 每次完成修改后，最终回复必须列出修改文件、验证命令和验证结果；若命令未运行，必须说明原因。  
**示例**:
```text
修改: W:\PixGo\app\src\main\java\com\pixgo\app\core\transfer\TransferManager.kt
验证: ./gradlew test --tests "com.pixgo.app.core.transfer.*" 通过
未运行: connectedAndroidTest，当前未连接设备
```
**违规特征**: 只说“已优化”“应该没问题”；隐藏测试失败；把未执行的真机验证写成已完成。

### R04: 不做无边界重构
**断言**: 单次任务不得重写整层架构、替换技术栈、重命名大批文件或移动跨模块职责，除非用户明确要求并已有 `.Codex/plans/` 方案。  
**示例**:
```text
允许: 在 TransferManager 中修复断点续传状态恢复 bug，并补充单元测试。
禁止: 把全部 ViewModel 改成新的状态管理框架，或把 Compose UI 全面重做。
```
**违规特征**: 为了修一个按钮文案改动整个主题系统；为了解决一个 DAO 查询问题重写数据库层。

---

## 02-技术栈与核心库

### R05: 技术栈版本必须锁定到 Gradle 版本目录
**断言**: 所有依赖版本必须来自 `W:\PixGo\gradle\libs.versions.toml`；禁止在 `app\build.gradle.kts` 中硬编码新版本号。  
**示例**:
```kotlin
// app/build.gradle.kts
dependencies {
    implementation(libs.room.runtime)
    implementation(libs.datastore.preferences)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
```
**违规特征**: `implementation("androidx.room:room-runtime:2.7.0")`；未更新版本目录却直接添加 `implementation("...")`。

### R06: 当前技术栈事实不得臆造
**断言**: PixGo 当前锁定为 Android Gradle Plugin `8.7.3`、Gradle `8.10.2`、Kotlin `2.1.20`、KSP `2.1.20-1.0.31`、Java `17`、Compose BOM `2025.05.01`、Room `2.7.0`、Hilt `2.55`；文档和代码不得写入不一致版本。  
**示例**:
```toml
# gradle/libs.versions.toml
[versions]
agp = "8.7.3"
kotlin = "2.1.20"
compose-bom = "2025.05.01"
room = "2.7.0"
hilt = "2.55"
```
**违规特征**: README 写 Kotlin 1.9；代码注释说 Android 14/API 35；新增文档推荐 Compose BOM 2024.x。

### R07: Android 构建参数以 app/build.gradle.kts 为唯一真相
**断言**: 应用 ID、SDK、版本号必须从 `W:\PixGo\app\build.gradle.kts` 读取；发布文档、CHANGELOG、APK 名称不得与当前 `versionName` / `versionCode` 冲突（现为 `1.0.1` / `2`）。  
**示例**:
```kotlin
android {
    namespace = "com.pixgo.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pixgo.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
    }
}
```
**违规特征**: 发布说明写 `v1.1.0` 但 Gradle 为 `1.0.1`；APK 命名与 `versionName` 不一致。

### R08: 新依赖必须经过轻量评审
**断言**: 新增或升级第三方依赖前，必须在 `.Codex/plans/` 说明替代方案、维护状态、许可证、APK 体积影响、安全风险；未完成评审不得修改 `libs.versions.toml`。  
**示例**:
```markdown
## 依赖评审
- 依赖: org.example:image-loader:1.2.3
- 替代方案: 使用现有 Compose/BitmapFactory 实现
- 许可证: Apache-2.0
- 体积影响: 约 +180KB
- 安全风险: 无已知 CVE，2026-06-17 查询
```
**违规特征**: 为一个小工具函数新增大型工具库；升级 Hilt/Room 但未说明 migration 或 KSP 兼容性。

---

## 03-目录与架构规范

### R09: 模块职责必须落在固定目录
**断言**: 生产代码必须位于 `W:\PixGo\app\src\main\java\com\pixgo\app\`，并按职责放入固定包；连接管理放 `core\connection\`，传输放 `core\transfer\`，文件操作放 `core\file\`，安全放 `core\security\`，数据库放 `data\`，页面放 `ui\screens\`，复用组件放 `ui\components\`，主题放 `ui\theme\`，ViewModel 放 `viewmodel\`，Hilt 模块放 `di\`。  
**示例**:
```text
W:\PixGo\app\src\main\java\com\pixgo\app\core\transfer\TransferManager.kt
W:\PixGo\app\src\main\java\com\pixgo\app\data\PixGoDatabase.kt
W:\PixGo\app\src\main\java\com\pixgo\app\ui\screens\TransferScreen.kt
W:\PixGo\app\src\main\java\com\pixgo\app\viewmodel\TransferViewModel.kt
```
**违规特征**: 在 `ui\screens\` 中直接写 FTP Server 逻辑；在 ViewModel 中创建 Room database；在根包堆放 `Utils.kt`。

### R10: 架构方向必须单向依赖
**断言**: UI 只能依赖 ViewModel 和 UI model；ViewModel 只能依赖 repository/core manager；core 不得依赖 Compose UI；data 不得依赖 `ui\screens` 或 `viewmodel`。  
**示例**:
```kotlin
@HiltViewModel
class TransferViewModel @Inject constructor(
    private val transferManager: TransferManager
) : ViewModel() {
    val uiState: StateFlow<TransferUiState> = transferManager.uiState
}
```
**违规特征**: `TransferManager` import `androidx.compose.*`；DAO 调用 ViewModel；Repository 持有 Activity 或 NavController。

### R11: 命名必须匹配 Kotlin 与 Android 资源规范
**断言**: Kotlin 类文件使用 `PascalCase.kt`，方法与变量使用 `camelCase`，常量使用 `UPPER_SNAKE_CASE`，资源文件使用 `snake_case.xml`。  
**示例**:
```kotlin
private const val DEFAULT_FTP_PORT = 2221

class FtpCredentialManager @Inject constructor(
    private val dataStore: DataStore<Preferences>
)
```
**违规特征**: `ftpCredentialManager.kt`；`DefaultFtpPort` 常量；`activity-Main.xml`。

### R12: 测试文件不得放项目根目录
**断言**: JVM 单元测试必须放 `W:\PixGo\app\src\test\java\com\pixgo\app\`，仪器化/Compose 测试必须放 `W:\PixGo\app\src\androidTest\java\com\pixgo\app\`，E2E 脚本才可放 `W:\PixGo\tests\`。  
**示例**:
```text
app/src/test/java/com/pixgo/app/core/transfer/TransferResumePolicyTest.kt
app/src/androidTest/java/com/pixgo/app/data/database/MigrationTest.kt
tests/usb-transfer-e2e.ps1
```
**违规特征**: `W:\PixGo\TransferManagerTest.kt`；把 Compose UI 测试放到 `app/src/test` 且依赖设备 API。

---

## 04-核心铁律与避坑

### R13: FTP 凭据不得硬编码或明文持久化
**断言**: 生产代码不得出现固定 FTP 用户名/密码组合如 `a/a`；FTP 密码必须由安全组件生成并经 Android Keystore 保护后再持久化到 DataStore。  
**示例**:
```kotlin
class FtpCredentialManager @Inject constructor(
    private val keyStoreManager: KeyStoreManager,
    private val dataStore: DataStore<Preferences>
) {
    suspend fun savePassword(rawPassword: String) {
        val encrypted = keyStoreManager.encrypt(rawPassword.encodeToByteArray())
        dataStore.updateData { preferences ->
            preferences.toMutablePreferences().apply {
                this[FTP_PASSWORD] = encrypted.base64
            }
        }
    }
}
```
**违规特征**: `val password = "a"`；日志输出 FTP 密码；DataStore 保存未加密密码。

### R14: 权限必须最小化
**断言**: `AndroidManifest.xml` 只能声明 PixGo 核心传输所需权限；新增 `CAMERA`、`ACCESS_FINE_LOCATION`、通讯录、短信等权限必须先写 `.Codex/plans/` 并获得确认。  
**示例**:
```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
<uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" />
```
**违规特征**: 为了“以后可能拍照”添加 `android.permission.CAMERA`；无说明添加定位权限。

### R15: 日志必须脱敏且遵守级别
**断言**: 敏感信息不得进入日志；调试细节只允许 `debug`，业务关键流使用 `info`，可恢复异常使用 `warning`，需要关注的失败使用 `error`。  
**示例**:
```kotlin
appLogger.info("FTP server started on port=$port user=${username.masked()}")
appLogger.error("Transfer failed: ${error.safeMessage()}", error)
```
**违规特征**: `Log.d("ftp", "password=$password")`；把异常堆栈吞掉；所有日志都用 `error`。

### R16: 核心性能路径不得阻塞主线程
**断言**: USB 枚举、缩略图读取、文件复制、FTP IO、数据库批量操作必须在协程 IO 调度器或后台任务中执行；Compose Composable 内不得直接执行阻塞 IO。  
**示例**:
```kotlin
withContext(Dispatchers.IO) {
    transferManager.copyFromCamera(source, destination)
}
```
**违规特征**: 在 `@Composable` 中调用 `File.readBytes()`；在主线程枚举 USB 文件；Room 批量写入不使用 suspend/事务。

### R17: 不做 PixGo 产品边界外功能
**断言**: PixGo 专注 USB 快速传输、FTP 接收、基础文件管理；复杂图片编辑、云存储同步、社交分享、AI 功能默认禁止，除非用户明确提出并完成方案评审。  
**示例**:
```text
允许: 增强导入历史筛选、缩略图缓存、FTP 凭据安全。
禁止: 新增云盘同步、AI 自动修图、社交平台发布。
```
**违规特征**: 在修复传输 bug 时顺手加入云同步入口；新增 AI 分类功能但没有需求和维护人。

---

## 05-UI与组件规范

### R18: Compose UI 必须使用 Material3 设计令牌
**断言**: UI 颜色、字体、形状、间距优先通过 `MaterialTheme` 和 PixGo 主题 token 引用；组件内禁止硬编码十六进制色值。  
**示例**:
```kotlin
@Composable
fun TransferStatusCard(state: TransferUiState) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            text = state.title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium
        )
    }
}
```
**违规特征**: `Color(0xFF2196F3)` 散落在 Screen；自定义全局颜色但未接入 `ui\theme`；组件内硬编码字体大小形成多套视觉体系。

### R19: 主题变量必须集中在 ui/theme
**断言**: 颜色、Typography、Shape、暗色/亮色主题必须集中在 `W:\PixGo\app\src\main\java\com\pixgo\app\ui\theme\`；页面不得定义独立主题系统。  
**示例**:
```kotlin
// ui/theme/Theme.kt
@Composable
fun PixGoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = pixGoColorScheme(),
        typography = PixGoTypography,
        content = content
    )
}
```
**违规特征**: `TransferScreen.kt` 内定义一套 `val Blue = Color(...)`；Settings 页面和 Home 页面使用互不兼容的颜色常量。

### R20: 可复用组件必须进入 ui/components
**断言**: 被两个及以上 Screen 使用的 Compose 组件必须放入 `W:\PixGo\app\src\main\java\com\pixgo\app\ui\components\`；页面私有组件才允许留在 `ui\screens\` 文件内。  
**示例**:
```kotlin
// ui/components/TransferProgressBar.kt
@Composable
fun TransferProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    LinearProgressIndicator(progress = { progress }, modifier = modifier)
}
```
**违规特征**: Home、FTP、Transfer 页面各自复制一份进度条；公共错误提示散落在多个 Screen。

### R21: UI 必须有稳定测试标识
**断言**: 关键按钮、列表、传输状态、错误提示必须使用 `PixGoTestTags` 或集中常量提供 `Modifier.testTag(...)`；不得在测试中依赖易变中文文本定位核心控件。  
**示例**:
```kotlin
Button(
    modifier = Modifier.testTag(PixGoTestTags.START_TRANSFER_BUTTON),
    onClick = onStartTransfer
) {
    Text(text = title)
}
```
**违规特征**: Compose 测试只用 `onNodeWithText("开始传输")` 查找核心按钮；每个测试自己硬编码 tag 字符串。

---

## 06-通信与数据获取规范

### R22: USB 与 FTP 传输状态必须显式建模
**断言**: 传输、连接、导入、备份等长任务必须用 sealed class 或明确 data class 表达 Idle/InProgress/Success/Failed/Cancelled 等状态；不得用多个散乱 Boolean 组合表达核心流程。  
**示例**:
```kotlin
sealed class OperationState {
    data object Idle : OperationState()
    data class InProgress(val progress: Float) : OperationState()
    data class Success(val result: String) : OperationState()
    data class Failed(val error: String) : OperationState()
}
```
**违规特征**: `isLoading`、`isSuccess`、`hasError` 同时为 true；错误状态没有可恢复信息；取消和失败不可区分。

### R23: FTP 服务端配置必须来源于安全配置层
**断言**: FTP 端口、用户名、密码、根目录必须通过 repository/security manager 注入或读取，禁止在 UI 或 FTP server 启动处直接硬编码。  
**示例**:
```kotlin
class FtpSessionManager @Inject constructor(
    private val credentialManager: FtpCredentialManager,
    private val settingsRepository: SettingsRepository
) {
    suspend fun start() {
        val credential = credentialManager.currentCredential()
        val port = settingsRepository.ftpPort.first()
        startServer(port, credential)
    }
}
```
**违规特征**: `FtpConnectScreen` 拼 FTP 地址和密码；FTP Server 类内部写死 `2221` 且不可配置。

### R24: 后台可靠任务必须使用 WorkManager
**断言**: 需要跨进程、跨应用重启或系统调度的后台任务必须使用 WorkManager `2.10.0`；短生命周期页面任务可使用 `viewModelScope`。  
**示例**:
```kotlin
val request = OneTimeWorkRequestBuilder<BackupWorker>()
    .setInputData(inputData)
    .build()
workManager.enqueue(request)
```
**违规特征**: 用裸 `GlobalScope.launch` 做备份；Activity 销毁后仍依赖页面协程完成关键文件写入。

### R25: 网络和文件错误必须可恢复
**断言**: USB/FTP/文件 IO 错误必须转换为用户可理解、日志可追踪的错误对象；不得只抛裸异常到 UI。  
**示例**:
```kotlin
sealed class TransferError(val userMessage: String) {
    data object UsbPermissionDenied : TransferError("USB 权限未授权")
    data class IoFailure(val path: String) : TransferError("文件写入失败")
}
```
**违规特征**: UI 显示 `java.io.EOFException`；catch 后只返回 `false`；没有 retry/skip/cancel 决策入口。

---

## 07-i18n轻量规范

### R26: 文案必须集中管理
**断言**: 用户可见文案必须放在 Android string resources 或现有语言文案模型中；ViewModel 和 core 层不得散落硬编码 UI 文案。  
**示例**:
```xml
<!-- app/src/main/res/values/strings.xml -->
<string name="transfer_start">开始传输</string>
<string name="transfer_failed">传输失败</string>
```
**违规特征**: `TransferManager` 返回中文整句给 UI；多个 Screen 复制同一文案；错误文案只存在于测试里。

### R27: 当前阶段中文优先但不得阻断扩展
**断言**: 若继续使用 `AppLanguage.CHINESE`，语言状态必须集中在 repository/ViewModel 入口；新增页面不得创建私有语言枚举或重复语言切换逻辑。  
**示例**:
```kotlin
val currentLanguage: StateFlow<AppLanguage> = settingsRepository.currentLanguage
```
**违规特征**: 每个 Screen 自己维护 `var isChinese`; 在 Composable 内写大量 `if (language == ...)` 分支。

---

## 08-数据库与状态管理规范

### R28: Room schema 变更必须包含 migration 与测试
**断言**: 修改 `@Entity`、DAO schema、`PixGoDatabase` version 时，必须导出 schema 到 `W:\PixGo\app\schemas`，并补充 `W:\PixGo\app\src\androidTest\java\com\pixgo\app\data\database\MigrationTest.kt` 或同目录迁移测试。  
**示例**:
```kotlin
@Database(
    entities = [TransferRecordEntity::class],
    version = 12,
    exportSchema = true
)
abstract class PixGoDatabase : RoomDatabase()
```
**违规特征**: 只改 entity 字段不升 version；删除字段无 migration；schema 文件未更新。

### R29: DataStore 只保存偏好与轻量安全配置
**断言**: DataStore Preferences `1.1.4` 用于设置、语言、FTP 加密凭据等轻量键值；大量传输历史、文件索引、可查询数据必须进入 Room。  
**示例**:
```kotlin
val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pixgo_settings"
)
```
**违规特征**: 把几千条传输历史序列化进 DataStore；用 DataStore 做分页查询；用 Room 保存一次性 UI 开关。

### R30: StateFlow 必须私有可变、公开只读
**断言**: ViewModel/core manager 内部可以使用 `MutableStateFlow`，公开 API 必须为 `StateFlow` 或 `asStateFlow()`；外部模块不得直接修改状态。  
**示例**:
```kotlin
private val _uiState = MutableStateFlow(TransferUiState())
val uiState: StateFlow<TransferUiState> = _uiState.asStateFlow()
```
**违规特征**: `val uiState = MutableStateFlow(...)` 暴露给 UI；Composable 直接修改 manager 内部状态。

### R31: Repository 是数据边界
**断言**: UI 和 ViewModel 不得直接访问 DAO、DataStore、文件系统或 Keystore；必须通过 repository/core manager 暴露的 suspend/Flow API。  
**示例**:
```kotlin
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    val settings: StateFlow<AppSettings> = settingsRepository.settings
}
```
**违规特征**: Screen 调用 `Room.databaseBuilder`；ViewModel 直接读写 Keystore；UI 中创建 `File` 并执行业务保存。

---

## 09-测试与发布规范

### R32: 核心链路必须有闭环测试
**断言**: 文件传输、设备连接识别、文件类型判断、缩略图加载、数据库操作、安全凭据必须有单元测试或仪器化测试；核心传输与安全模块目标覆盖率为 80%，项目阶段整体目标为 60%。  
**示例**:
```text
app/src/test/java/com/pixgo/app/core/transfer/TransferResumePolicyTest.kt
app/src/test/java/com/pixgo/app/core/security/FtpCredentialManagerTest.kt
app/src/androidTest/java/com/pixgo/app/data/database/MigrationTest.kt
```
**违规特征**: 修复 FTP 凭据但没有安全测试；修改缩略图缓存但没有 OOM/边界测试；只手工点击验证。

### R33: 验证命令必须贴近改动范围
**断言**: 文档改动可跳过 Gradle 构建但需说明； Kotlin/资源改动至少运行相关 `./gradlew test` 或精确测试；发布/manifest/Room/Compose 改动需补充 lint、connectedAndroidTest 或说明设备缺失。执行 `connectedAndroidTest`、`connectedDebugAndroidTest` 或其它真机/仪器化测试后，必须重新将应用安装回目标设备，因为测试流程可能自动卸载软件；若设备在线，执行 `adb install -r -t .\app\build\outputs\apk\debug\app-debug.apk`，最终回复必须列出重新安装结果；若设备离线，必须说明未安装原因。  
**示例**:
```powershell
.\gradlew test --tests "com.pixgo.app.core.transfer.*"
.\gradlew lint
.\gradlew connectedAndroidTest
adb install -r -t .\app\build\outputs\apk\debug\app-debug.apk
```
**违规特征**: 修改核心传输后不跑任何测试；测试失败仍声称完成；需要真机却不说明未验证；跑完真机/仪器化测试后没有把应用重新安装回设备。

### R34: 发布事实必须统一
**断言**: 发布前必须同步 `app\build.gradle.kts`、`CHANGELOG.md`、Git tag、About 页面版本、APK 文件名；版本号以 `app\build.gradle.kts` 为唯一真相。  
**示例**:
```powershell
$VERSION = Select-String -Path app\build.gradle.kts -Pattern 'versionName = "(.+)"'
git tag | Select-String "v$($VERSION.Matches.Groups[1].Value)"
```
**违规特征**: CHANGELOG 漏版本；About 页面显示旧版本；tag 与 APK 文件名不一致。

### R34.1: 对外 APK 必须是 minify 的 release 包（禁止 debug）
**断言**: GitHub Release / 对外分发的安装包**只能**来自 `./gradlew assembleRelease` 的 `app/build/outputs/apk/release/` 产物；`release` buildType 必须 `isMinifyEnabled = true` 且 `isShrinkResources = true`；上传前重命名为 `pixgo-${versionName}.apk`。  
**体积门禁**: minify 后基线约 7–12MB（V1.0.0/1.0.1 ≈ 7.9MB）。`> 20MB` 视为未压缩/误用 debug，**阻断发布**；`> 15MB` 警告。  
**禁止**:
- 上传 `assembleDebug` 产物、`app-debug.apk`、路径或文件名含 `debug` 的包
- 用「安装能跑」代替「发布包正确」——debug 包可装但体积约 40MB+，不得上架
- 放宽 `isMinifyEnabled` / 关闭 `shrinkResources` 却仍当正式版发布

**示例**:
```bash
./gradlew assembleRelease
# 仅使用 release 目录
cp app/build/outputs/apk/release/app-release-unsigned.apk "pixgo-$(grep versionName app/build.gradle.kts | sed 's/.*"\(.*\)".*/\1/').apk"
# 门禁
bash scripts/pre-release-check.sh
# 或
bash tests/scripts/r8-version-fact.sh
```
**违规特征**: Release 页 APK ≈40MB+；资产名为 `app-debug.apk`；从 `outputs/apk/debug/` 拷贝上传；跳过 `pre-release-check.sh` 第 8 项。  
**历史**: V1.0.1 曾误传 debug 包（~44MB），已用 release（~7.9MB）替换；本规则防止复发。

### R35: 重要决策必须归档 ADR
**断言**: 安全、数据库、依赖、架构、发布流程等重要变更完成后，必须在 `W:\PixGo\docs\decisions\ADR-NNNN-title.md` 归档背景、决策、后果和备选方案。  
**示例**:
```markdown
# ADR-0001: 使用 Android Keystore 保护 FTP 凭据

## 状态
已实施 (2026-06-17)

## 背景
FTP 固定弱密码和明文保存会带来本地与局域网攻击风险。

## 决策
使用 Android Keystore 加密 FTP 密码，DataStore 仅保存密文。

## 后果
- 降低凭据泄露风险
- 需要覆盖密钥不可用和迁移失败场景

## 备选方案
1. 仅随机密码但明文保存 - 未采纳，重启后仍可泄露。
```
**违规特征**: 完成 schema 重构但没有 ADR；引入新依赖但没有记录为什么。

---

## 10-Roadmap 与完成定义

### R36: Roadmap 必须写成问题、影响、动作、完成标准
**断言**: Roadmap 条目不得只写“优化性能”“提升体验”；必须包含可验证的完成标准。  
**示例**:
```markdown
**问题**: USB 缩略图加载慢，首次浏览 100 张照片可能等待 5-10 秒。
**影响**: 用户无法快速确认导入内容，缓存命中率低于 60%。
**动作**:
- 按设备类型和文件数量自适应预取
- 使用有界 LRU 缓存
- 显示预取进度
**完成标准**:
- 小列表预取 < 3 秒
- 缓存命中率 > 70%
- `./gradlew test` 通过，真机完成一次 USB 浏览验证
```
**违规特征**: `- 提升稳定性`；`- 优化 UI`；没有指标和验证方式。

### R37: 任务完成必须满足 PixGo Definition of Done
**断言**: 一个任务只有在功能实现、测试通过、必要文档更新、性能/安全影响说明、无已知阻塞问题后才可标记完成；真机验证无法执行时必须明确写出未执行原因。  
**示例**:
```text
完成标准:
- 功能: FTP 凭据重启后仍可读取
- 测试: FtpCredentialManagerTest 通过
- 文档: ADR-0002 已归档
- 安全: 日志无明文密码
- 真机: 未执行，当前未连接 Android 设备
```
**违规特征**: 只编译通过就声称发布可用；安全变更没有安全测试；未更新 CHANGELOG 却完成发布任务。

---

## 10.5-README 与对外文档规范

### R38: README 必须遵循 SuYan 风格产品说明结构
**断言**: 根目录 `README.md` 是对外产品说明，不是技术备忘。改写或新增 README 内容时，必须对齐 [SuYan README](https://github.com/guliacer/SuYan) 的结构与语气；禁止退回「纯功能 bullet + 技术栈表」的极简草稿。  
**固定结构（顺序不得随意打乱）**:
1. 居中标题区：语言切换、产品名、一句话定位、核心能力短句、导航锚点、徽章
2. 主界面截图 + 简短说明（`photo/` 相对路径，手机截图建议宽度 `360`）
3. 开源 / 免费提示引用块
4. `✨ 核心亮点`
5. `🚀 功能全景`（按用户使用顺序分模块；模块内先文字能力，再配截图）
6. `📥 快速开始`（系统要求表 + 安装步骤 + USB/FTP 摘要）
7. `❓ 常见问题`（`<details>` 折叠）
8. 架构与技术栈、安全、致谢、许可与联系

**多语言文件**:
- 简体中文：`README.md`（默认入口）
- 英语：`README.en.md`
- 日语：`README.ja.md`（排在英语之后）
- 三种语言必须互链：`简体中文 | English | 日本語`，当前语言加粗
- 章节结构、截图文件、能力边界三语保持一致；只翻译文案，不各写一套功能

**截图资产规则**:
- 演示图统一放在 `W:\PixGo\photo\`
- 使用有序文件名，例如 `01-home.webp`、`03-usb-guide.webp`
- 统一使用 **WebP（q95、保留原始分辨率）**，不要提交原始 PNG：同内容 PNG 约 11.7MB，WebP 约 2.3MB，clone 成本差 5 倍
- README 内引用必须是相对路径：`./photo/xxx.webp`
- 不得只写 `[截图占位]` 而不落真实文件
- 新增截图时同步更新对应功能模块与三语 README，不要把所有图堆到文末「截图墙」

**内容边界**:
- 版本号、技术栈版本必须与 `app/build.gradle.kts`、`gradle/libs.versions.toml` 一致
- 保存目录与「自动同步到相册」必须写成两个独立概念
- FTP 凭据说明必须以应用内当前显示为准，禁止写死弱密码
- 技术实现细节、ADR、开发约束写 `docs/` / `AGENTS.md` / `CLAUDE.md`，不要塞进 README 主体

**违规特征**:
- 把 README 改回只有功能列表和 Gradle 表
- 只更新中文、漏掉 `README.en.md` / `README.ja.md`
- 截图路径指向 uploads 临时目录或绝对本机路径
- 功能说明与截图顺序错位
- 为「好看」虚构未实现功能

**示例**:
```markdown
<div align="center">
# PixGo
**简体中文** | [English](./README.en.md) | [日本語](./README.ja.md)
...
<img src="./photo/01-home.webp" alt="PixGo 首页" width="360" />
</div>

## ✨ 核心亮点
## 🚀 功能全景
### 🔌 USB 导入
<img src="./photo/03-usb-guide.webp" alt="USB 教程" width="360" />
## 📥 快速开始
## ❓ 常见问题
```

---

## 11-快速命令

### 常用读取命令
```powershell
Get-Content -Raw AGENTS.md
Get-Content -Raw app\build.gradle.kts
Get-Content -Raw gradle\libs.versions.toml
rg -n "TODO|FIXME|versionName|@Database|MutableStateFlow" app docs
```

### 常用验证命令
```powershell
.\gradlew test
.\gradlew lint
.\gradlew assembleDebug
.\gradlew connectedAndroidTest
adb install -r -t .\app\build\outputs\apk\debug\app-debug.apk
```

### 发布检查命令
```powershell
$versionLine = Select-String -Path app\build.gradle.kts -Pattern 'versionName = "(.+)"'
$versionLine.Matches.Groups[1].Value
git tag
```

---

## 12-维护信息

**维护者**: PixGo Team  
**最后审核**: 2026-08-08  
**下次审核**: 2026-09-17  
**规则变更要求**: 修改本文件属于项目治理规则变更；必须在最终回复中说明新增、删除或收紧的规则，并建议同步 README/CLAUDE.md 中重复治理内容。
