# FTP 模式关键参数自定义配置

## 状态
待确认

## 问题
当前 FTP 模式配置能力不足：启动前主要只能编辑端口，用户名和密码仍依赖默认 `a/a`，保存位置来自全局保存路径但缺少 FTP 启动前的集中预览、校验和确认流程。现有 `FtpCredentialManager` 还会把 FTP 密码以明文写入 DataStore，不满足项目 R13 对 Keystore 保护和非固定弱密码的要求。

## 影响
- 影响 FTP 接收页面、FTP 服务启动流程、凭据持久化和重置行为。
- 影响 DataStore 中旧 FTP 凭据的读取和迁移。
- 影响设置页保存路径与 FTP 接收路径之间的展示一致性。
- 不修改 Room schema，不新增权限，不新增第三方依赖。

## 方案
1. 新增 FTP 配置模型与校验结果
   - 在 `core/security` 或 `core/transfer` 增加明确的 `FtpServerConfig` / `FtpConfigValidationResult` 数据模型。
   - 字段至少包含 `username`、`password`、`port`、`savePath` / `saveDirectoryPath`。
   - 校验规则：
     - 用户名去除首尾空白后不能为空，禁止包含控制字符、路径分隔符和空白登录名。
     - 密码长度至少 8 位，至少包含字母和数字；允许更强但不强制特殊字符，避免相机输入过度困难。
     - 端口必须为 1..65535。
     - 保存路径通过 `FileSaveHelper.resolveConfiguredPath()` 解析后必须可创建、是目录且可写；失败时返回用户可理解的错误。

2. 改造 FTP 凭据持久化
   - `FtpCredentialManager` 注入 `KeyStoreManager` 和 `AppLogger`。
   - DataStore 仅保存用户名、端口、加密密码 payload、IV/tag 等必要密文字段；不再保存明文密码。
   - 启动时读取配置并解密；若发现旧明文 `ftp_password`，执行一次性迁移：读取旧值、使用 `KeyStoreManager.ALIAS_FTP_CREDENTIALS` 加密、删除旧明文字段。
   - 默认新安装不再固定 `a/a`；生成满足复杂度的随机密码，同时保留用户手动改为兼容相机输入的强密码。
   - 日志只记录脱敏用户名和配置状态，不记录密码。

3. 在 FTP 页面提供启动前配置与预览
   - 在 `FtpConnectScreen` 的 setup 状态加入可编辑字段：用户名、密码、端口、保存位置。
   - 提供“预览配置”区域，展示启动前最终生效的 Host、Port、User、保存目录、被遮罩的密码强度/长度，不直接在日志输出密码。
   - 保存路径优先复用现有全局保存路径逻辑；如需要选择目录，沿用设置页已有保存路径交互，不新增权限。
   - “启动 FTP”按钮仅在校验通过时可用；校验错误显示在字段附近，并使用 `PixGoTestTags` 增加稳定测试标识。
   - 已启动状态展示当前生效配置，提示修改需停止并重新启动后生效。

4. 启动时准确加载配置
   - `FtpSessionManager.startReceiver()` 在 IO 协程中读取已保存配置，校验后构造 `FtpServer`。
   - `FtpServer.start(credentials)` 继续只接受明确凭据，不从 UI 或硬编码读取参数。
   - `buildCameraSetupSummary()` 使用已加载的生效配置，避免 UI 草稿值和运行中配置混淆。

5. 测试
   - JVM 单元测试：
     - FTP 配置校验覆盖用户名、密码复杂度、端口、路径解析。
     - `FtpCredentialManagerTest` 覆盖加密保存、读取恢复、旧明文迁移、重置生成安全默认值。
     - `FtpSessionManager` 或相关 helper 覆盖启动前校验失败不会启动服务。
   - Compose 仪器化测试：
     - FTP setup 卡片可编辑用户名、密码、保存位置和端口。
     - 预览区域随输入更新。
     - 校验失败时启动按钮不可用并显示错误。
   - 验证命令：
     - `.\gradlew.bat :app:testDebugUnitTest --no-configuration-cache`
     - `.\gradlew.bat :app:connectedDebugAndroidTest --no-configuration-cache`，若无设备则说明未执行原因。

## 完成标准
- 用户可在 FTP 服务启动前配置用户名、密码、保存位置和端口。
- 所有参数在生效前有预览，并在校验通过后才能保存或启动。
- FTP 服务启动时加载的是已保存且校验通过的配置。
- FTP 密码不再以明文持久化；旧明文字段可迁移到 Keystore 加密存储。
- 日志不包含 FTP 明文密码。
- 相关单元测试和 Compose 测试覆盖上述路径。
- 重要安全决策完成后补充 ADR。

## 依赖评审
不新增或升级第三方依赖。使用现有 DataStore、Android Keystore、Compose Material3、Hilt 和 Apache FtpServer。
