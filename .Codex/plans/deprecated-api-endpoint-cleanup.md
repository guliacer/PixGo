# Deprecated API Endpoint Cleanup

## 问题

项目需要系统盘点 API 端点和源码中已标记弃用的 API。当前生产代码未发现自建 HTTP API 路由或 Retrofit/OkHttp 端点实现，但存在内部 `@Deprecated` 兼容 API：

- `EncryptionManager` 的内存密钥兼容方法和字段
- `DEFAULT_USB_CAMERA_NAME` 旧常量

## 影响

删除这些兼容 API 可以减少弱安全路径和旧 i18n 常量残留。现有调用已迁移到 `KeyStoreManager`、`EncryptionManager` 的 KeyStore 路径，以及 `defaultUsbCameraName(language)`。

## 方案

- 移除 `EncryptionManager` 中仅用于旧内存密钥的弃用实现。
- 移除 `DEFAULT_USB_CAMERA_NAME` 旧常量。
- 新增 API 审计文档，记录当前外部端点、内部服务端点和弃用 API 清理结果。
- 使用搜索确认无 `@Deprecated` / `deprecated` 生产代码残留。

## 完成标准

- `rg "@Deprecated|deprecated" app/src/main/java` 无生产代码残留。
- `.\gradlew.bat :app:compileDebugKotlin` 通过。
- `.\gradlew.bat :app:testDebugUnitTest` 通过。
- `.\gradlew.bat :app:lintDebug` 通过。
- 若执行仪器化测试，测试后重新安装 debug APK 到设备。
