# 测试依赖修复

## 问题
`./gradlew.bat :app:testDebugUnitTest --no-configuration-cache` 在测试编译阶段失败，测试代码引用了 `kotlinx.coroutines.test.runTest` 和 `org.mockito.kotlin.*`，但版本目录和 `app` 模块未声明对应测试依赖。

## 影响
- JVM 单元测试无法编译，当前质量闸口不可用。
- 影响备份、安全、DJI USB 等已有测试文件。

## 依赖评审
- 依赖: `org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2`
- 替代方案: 手写 `runBlocking`/测试调度器替代；不采纳，现有测试已采用官方协程测试库 API。
- 许可证: Apache-2.0
- 体积影响: 仅 `testImplementation`，不进入 APK。
- 安全风险: 仅测试作用域，无运行时暴露面。

- 依赖: `org.mockito.kotlin:mockito-kotlin:5.4.0`
- 替代方案: 直接使用 Mockito Java API 或手写 fake；不采纳，现有测试已大量使用 Kotlin 扩展 API。
- 许可证: MIT
- 体积影响: 仅 `testImplementation`，不进入 APK。
- 安全风险: 仅测试作用域，无运行时暴露面。

## 方案
- 在 `gradle/libs.versions.toml` 新增测试依赖版本和库别名。
- 在 `app/build.gradle.kts` 通过版本目录新增 `testImplementation`。

## 完成标准
- `./gradlew.bat :app:testDebugUnitTest --no-configuration-cache` 至少通过测试依赖解析和编译阶段。
- 若出现测试断言或 Android JVM 环境限制，再按失败点继续收敛。
