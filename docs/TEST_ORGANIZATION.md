# PixGo 测试组织规范
> 统一测试文件管理,避免根目录污染

**版本**: V1.0  
**更新日期**: 2026-06-16  
**状态**: ✅ 强制执行

---

## 1. 测试目录结构

### 1.1 标准目录布局

```
PixGo/
├── app/
│   ├── src/
│   │   ├── main/                          # 主代码
│   │   │   └── java/com/pixgo/app/
│   │   │
│   │   ├── test/                          # 单元测试 (本地 JVM)
│   │   │   └── java/com/pixgo/app/
│   │   │       ├── core/                  # 核心逻辑测试
│   │   │       │   ├── transfer/
│   │   │       │   ├── connection/
│   │   │       │   ├── security/
│   │   │       │   └── file/
│   │   │       ├── viewmodel/             # ViewModel 测试
│   │   │       ├── ui/                    # UI 组件单元测试
│   │   │       └── utils/                 # 工具类测试
│   │   │
│   │   └── androidTest/                   # 仪器化测试 (需要设备)
│   │       └── java/com/pixgo/app/
│   │           ├── ui/                    # UI 集成测试
│   │           │   └── screens/
│   │           ├── integration/           # 端到端测试
│   │           │   ├── TransferIntegrationTest.kt
│   │           │   └── DatabaseIntegrationTest.kt
│   │           └── core/                  # 需要 Android 环境的测试
│   │               └── data/
│   │
│   └── build.gradle.kts
│
├── docs/                                  # 文档
│   ├── decisions/                         # 决策记录 (ADR, 已批准)
│   ├── RELEASE_REGRESSION.md              # 发布回归清单
│   ├── TEST_ORGANIZATION.md               # 本文件
│   └── API_ENDPOINT_AUDIT.md              # API / 端点审计
│
├── tests/                                 # 真机半自动 E2E
│   └── scripts/
│
├── scripts/                               # 构建脚本
│   └── pre-release-check.sh
│
└── build.gradle.kts
```

**❌ 禁止**: 在以下位置放置测试文件
- ❌ 项目根目录 (`PixGo/SomeTest.kt`)
- ❌ `app/` 目录 (`app/SomeTest.kt`)
- ❌ `main/` 源码目录混合 (`main/java/.../Manager.kt` 和 `Manager_Test.kt`)

---

## 2. 测试文件命名规范

### 2.1 单元测试命名

**格式**: `{类名}Test.kt`

```kotlin
// 测试 TransferManager.kt
app/src/test/java/com/pixgo/app/core/transfer/TransferManagerTest.kt

// 测试 UsbMtpClient.kt
app/src/test/java/com/pixgo/app/core/connection/usb/UsbMtpClientTest.kt

// 测试 SettingsViewModel.kt
app/src/test/java/com/pixgo/app/viewmodel/SettingsViewModelTest.kt
```

### 2.2 集成测试命名

**格式**: `{功能域}IntegrationTest.kt`

```kotlin
// 端到端传输测试
app/src/androidTest/java/com/pixgo/app/integration/TransferIntegrationTest.kt

// 数据库迁移测试
app/src/androidTest/java/com/pixgo/app/integration/DatabaseMigrationTest.kt

// USB 连接流程测试
app/src/androidTest/java/com/pixgo/app/integration/UsbConnectionFlowTest.kt
```

### 2.3 UI 测试命名

**格式**: `{屏幕名}Test.kt` 或 `{组件名}Test.kt`

```kotlin
// 屏幕测试
app/src/androidTest/java/com/pixgo/app/ui/screens/SettingsScreenTest.kt
app/src/androidTest/java/com/pixgo/app/ui/screens/TransferHistoryScreenTest.kt

// 组件测试
app/src/androidTest/java/com/pixgo/app/ui/components/TransferProgressBarTest.kt
```

---

## 3. 测试分类与职责

### 3.1 单元测试 (`test/`)

**运行环境**: 本地 JVM (无需 Android 设备)  
**执行速度**: 快速 (<1 秒/测试)  
**依赖**: JUnit 4, Mockito, Kotlinx Coroutines Test

#### 适用场景
- ✅ 纯业务逻辑 (不依赖 Android Framework)
- ✅ 数据转换/计算 (SHA-256, 文件大小格式化)
- ✅ ViewModel 逻辑 (状态转换)
- ✅ Repository 接口测试 (Mock DAO)

#### 示例
```kotlin
// app/src/test/java/com/pixgo/app/core/transfer/TransferManagerTest.kt
@ExperimentalCoroutinesApi
class TransferManagerTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()
    
    private lateinit var transferManager: TransferManager
    private lateinit var mockUsbClient: UsbMtpClient
    
    @Before
    fun setup() {
        mockUsbClient = mock()
        transferManager = TransferManager(mockUsbClient, /* ... */)
    }
    
    @Test
    fun `startTransfer - when storage full - should fail with StorageFullException`() = runTest {
        // Arrange
        whenever(mockUsbClient.getAvailableSpace()).thenReturn(0L)
        
        // Act
        val result = transferManager.startTransfer(task)
        
        // Assert
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is StorageFullException)
    }
}
```

---

### 3.2 仪器化测试 (`androidTest/`)

**运行环境**: Android 设备/模拟器  
**执行速度**: 慢速 (5-30 秒/测试)  
**依赖**: AndroidX Test, Espresso, Compose UI Test

#### 适用场景
- ✅ UI 交互测试 (点击/滑动/输入)
- ✅ 数据库真实读写
- ✅ 需要 Context/Activity 的测试
- ✅ 权限请求流程
- ✅ 端到端业务流程

#### UI 测试示例
```kotlin
// app/src/androidTest/java/com/pixgo/app/ui/screens/SettingsScreenTest.kt
@HiltAndroidTest
class SettingsScreenTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)
    
    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()
    
    @Test
    fun settingsScreen_clickFtpToggle_shouldUpdateSetting() {
        // 导航到设置页
        composeTestRule.onNodeWithText("设置").performClick()
        
        // 点击 FTP 开关
        composeTestRule.onNodeWithTag("ftp_toggle").performClick()
        
        // 验证状态更新
        composeTestRule.onNodeWithText("FTP 服务已启用").assertIsDisplayed()
    }
}
```

#### 集成测试示例
```kotlin
// app/src/androidTest/java/com/pixgo/app/integration/TransferIntegrationTest.kt
@HiltAndroidTest
class TransferIntegrationTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)
    
    @Inject
    lateinit var database: PixGoDatabase
    
    @Inject
    lateinit var transferManager: TransferManager
    
    @Before
    fun setup() {
        hiltRule.inject()
    }
    
    @Test
    fun endToEndTransfer_withInterruption_shouldResumeSuccessfully() = runTest {
        // 1. 创建传输任务
        val task = createTestTask(fileCount = 100)
        database.transferTaskDao().insertTask(task)
        
        // 2. 启动传输
        transferManager.startTransfer(task)
        delay(2000) // 传输 2 秒
        
        // 3. 模拟中断
        transferManager.cancelTransfer(task.id)
        
        // 4. 验证断点记录
        val checkpoint = database.checkpointDao().getCheckpoint(task.id)
        assertNotNull(checkpoint)
        assertTrue(checkpoint!!.completedFiles > 0)
        
        // 5. 恢复传输
        val resumeResult = transferManager.resumeTransfer(task.id)
        
        // 6. 验证完成
        assertTrue(resumeResult.isSuccess)
        assertEquals(100, resumeResult.getOrNull()?.totalFiles)
    }
}
```

---

## 4. 测试工具类

### 4.1 共享测试夹具 (Test Fixtures)

**位置**: `app/src/androidTest/java/com/pixgo/app/testutils/`

```kotlin
// app/src/androidTest/java/com/pixgo/app/testutils/TestFixtures.kt
object TestFixtures {
    fun createTestTransferTask(
        id: String = "test-task-${UUID.randomUUID()}",
        fileCount: Int = 10,
        status: TransferStatus = TransferStatus.PENDING
    ): TransferTaskEntity {
        return TransferTaskEntity(
            id = id,
            source = ConnectionType.USB_MTP,
            destinationPath = "/sdcard/DCIM/Test",
            fileCount = fileCount,
            totalBytes = fileCount * 5L * 1024 * 1024, // 5MB 每个
            status = status,
            createdAt = System.currentTimeMillis()
        )
    }
    
    fun createMockUsbDevice(): UsbDevice {
        return mock {
            on { deviceId } doReturn 12345
            on { vendorId } doReturn 0x054C  // Sony
            on { productId } doReturn 0x0ABC
            on { deviceName } doReturn "/dev/bus/usb/001/002"
        }
    }
}
```

### 4.2 Compose 测试辅助

**位置**: `app/src/androidTest/java/com/pixgo/app/testutils/ComposeTestUtils.kt`

```kotlin
// app/src/androidTest/java/com/pixgo/app/testutils/ComposeTestUtils.kt
object ComposeTestUtils {
    /**
     * 等待 UI 进入特定状态
     */
    fun ComposeTestRule.waitUntilNodeWithTextExists(
        text: String,
        timeoutMs: Long = 5000
    ) {
        waitUntil(timeoutMs) {
            onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
    
    /**
     * 模拟文本输入
     */
    fun ComposeTestRule.typeTextInNode(tag: String, text: String) {
        onNodeWithTag(tag).performClick()
        onNodeWithTag(tag).performTextInput(text)
    }
}
```

---

## 5. 运行测试

### 5.1 Gradle 命令

```bash
# 运行所有单元测试 (快速)
./gradlew test

# 运行特定模块的单元测试
./gradlew :app:testDebugUnitTest

# 运行所有仪器化测试 (需要设备)
./gradlew connectedAndroidTest

# 运行特定测试类
./gradlew test --tests "com.pixgo.app.core.transfer.TransferManagerTest"

# 生成测试覆盖率报告
./gradlew jacocoTestReport
```

### 5.2 Android Studio 运行

1. **单个测试**: 点击测试方法左侧的绿色三角形
2. **整个测试类**: 右键类名 → Run 'ClassName'
3. **整个目录**: 右键 `test/` 或 `androidTest/` → Run Tests in 'test'

---

## 6. CI/CD 集成

### 6.1 GitHub Actions 配置

```yaml
# .github/workflows/test.yml
name: Run Tests

on:
  pull_request:
    branches: [ main, develop ]
  push:
    branches: [ main ]

jobs:
  unit-tests:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      
      - name: Set up JDK 17
        uses: actions/setup-java@v3
        with:
          java-version: '17'
          distribution: 'temurin'
      
      - name: Run unit tests
        run: ./gradlew test --stacktrace
      
      - name: Upload test results
        if: failure()
        uses: actions/upload-artifact@v3
        with:
          name: test-results
          path: app/build/test-results/

  instrumentation-tests:
    runs-on: macos-latest  # 使用 macOS 以支持硬件加速模拟器
    steps:
      - uses: actions/checkout@v3
      
      - name: Set up JDK 17
        uses: actions/setup-java@v3
        with:
          java-version: '17'
          distribution: 'temurin'
      
      - name: Run instrumentation tests
        uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: 33
          target: google_apis
          arch: x86_64
          script: ./gradlew connectedAndroidTest
      
      - name: Upload test results
        if: always()
        uses: actions/upload-artifact@v3
        with:
          name: instrumentation-test-results
          path: app/build/outputs/androidTest-results/
```

---

## 7. 测试覆盖率

### 7.1 目标覆盖率

| 模块 | 目标覆盖率 | 当前覆盖率 | 状态 |
|------|-----------|-----------|------|
| **core/transfer/** | 80% | 40% | 🟡 需提升 |
| **core/connection/** | 70% | 35% | 🟡 需提升 |
| **core/security/** | 100% | 0% | 🔴 紧急 |
| **core/file/** | 70% | 65% | 🟢 良好 |
| **viewmodel/** | 80% | 55% | 🟡 需提升 |
| **ui/screens/** | 60% | 60% | 🟢 达标 |
| **整体** | 60% | 35% | 🟡 需提升 |

### 7.2 查看覆盖率报告

```bash
# 生成覆盖率报告
./gradlew jacocoTestReport

# 打开报告
open app/build/reports/jacoco/jacocoTestReport/html/index.html
```

---

## 8. 迁移指南

### 8.1 清理根目录测试文件 (如果存在)

```bash
# 查找错误位置的测试文件
find . -maxdepth 2 -name "*Test.kt" -o -name "*test.kt"

# 移动到正确位置
# 示例: 将根目录的 SomeTest.kt 移动到 app/src/test/
mv SomeTest.kt app/src/test/java/com/pixgo/app/SomeTest.kt
```

### 8.2 更新导入路径

如果测试文件移动后,可能需要更新包名:

```kotlin
// 旧路径 (错误)
package com.pixgo.app

// 新路径 (正确)
package com.pixgo.app.core.transfer
```

---

## 9. 常见问题

### Q1: 为什么不能在根目录放测试文件?

**原因**:
1. **构建系统不识别**: Gradle 默认不扫描根目录的 `.kt` 文件
2. **代码组织混乱**: 测试与源码分离是最佳实践
3. **IDE 支持差**: Android Studio 无法正确识别测试类型
4. **CI/CD 问题**: 自动化脚本依赖标准目录结构

---

### Q2: 什么时候用单元测试 vs 仪器化测试?

**单元测试** (`test/`) - 优先选择:
- ✅ 不依赖 Android Framework (Context, Activity, Service)
- ✅ 纯逻辑计算/数据转换
- ✅ 需要快速反馈 (TDD 开发)

**仪器化测试** (`androidTest/`) - 必要时使用:
- ✅ UI 交互测试
- ✅ 数据库真实操作
- ✅ 需要硬件能力 (相机, USB, 传感器)
- ✅ 端到端业务流程

---

### Q3: 如何加速仪器化测试?

**优化策略**:
1. **使用模拟器快照**: 预加载测试数据
2. **拆分测试套件**: 并行运行 (Firebase Test Lab)
3. **Mock 外部依赖**: USB 设备, FTP 服务器
4. **最小化 UI 测试**: 优先覆盖关键流程

---

## 10. 检查清单

### PR 提交前
- [ ] 所有测试文件位于 `app/src/test/` 或 `app/src/androidTest/`
- [ ] 测试文件命名符合规范 (`*Test.kt`)
- [ ] 包名与源码目录结构匹配
- [ ] 本地运行 `./gradlew test` 通过
- [ ] 新功能包含测试覆盖
- [ ] 无根目录/`app/` 目录的测试文件遗留

---

**维护者**: PixGo 质量团队  
**反馈**: GitHub Issues  
**最后审查**: 2026-06-16
