# PixGo × 素言画廊同步改造：源码审查与实施方案（草案）

> 状态：总体功能方向与 App 内 OIDC 路线已获用户确认（2026-12-02）。本次审查 Gallery 独立 worktree 中未提交的 Photography API 1.1.0 原生 OIDC 草案，未修改 Gallery 仓库；PixGo 生产代码、依赖、权限和数据库仍未改。客户端按原生 Authorization Code + PKCE 路线推进；Gallery 草案已提出 Identity Bearer + 原生设备 UUID 绑定，但尚未合并/冻结，且 PixGo public client 登记、精确回调 URI 和真实 IdP 联调仍未完成。

## 1. 审查基线与结论

- 审查日期：2026-12-02。
- 仓库：W:\PixGo；分支：codex/prepare-feature-baseline；审查时工作树干净。
- 当前构建事实：applicationId com.pixgo.app，versionName 1.0.1 / versionCode 2，min/compile/target SDK 29/36/36，Room 10。版本目录与 version-lock.json 一致。
- 架构：单模块 :app；Kotlin、Compose Material3、Hilt、Coroutines、Room、DataStore、WorkManager 已在用。
- 现有基线证据：docs/BASELINE.md 记录 Baseline 构建（assembleDebug、lintDebug、assembleRelease）通过；未执行本轮构建，也没有本轮真机、USB 相机或 FTP 发送端验证。
- 结论：已有共同导入收尾器，是插入“本地导入完成 → 持久化云端待办”事件的最佳窄接缝；不能将 TransferTaskRecord 或内存队列直接当云上传队列。云上传仍与本地导入解耦。认证路线已确定为 App 原生 OIDC Authorization Code + PKCE。Gallery 独立 worktree 的未提交 API 1.1.0 草案已定义 Identity UserInfo 验证、不透明 Bearer 与原生安装 UUID 设备绑定；这解决了架构方向上的桥接缺口，但还不是冻结/发布契约。草案不证明 token 的 PixGo client_id/audience，client_id/精确 redirect 注册与真实 IdP 联调仍待办。逐文件稳定 ID、持久化 outbox 和后台长传策略仍需落实。

## 2. 源码审查结果

| 环节 | 当前实现与证据 | 对整合的影响 |
| --- | --- | --- |
| USB 导入完成 | core/transfer/TransferOrchestrator.kt:120-205 创建并持久化批次任务；:309-324 仅在 TransferStatus.Completed 后构造 CompletedTransferFile 并调用共同收尾器。传输目标先写 transfer-staging（:124-135）。 | 云同步不得插入复制中途；应使用收尾器返回的最终路径，而不是相机源路径或暂存路径。USB 有批次 taskId，但没有逐照片本地导入 ID。 |
| FTP 导入完成 | core/transfer/FtpServer.kt:142-166,246-257 在 FTP 上传/追加/重命名结束回调中解析本地文件并通知；FtpSessionManager.kt:254 接入回调；FtpImportCoordinator.kt:41-91 检查文件存在/类型，按路径、长度、mtime 建快照并调用共同收尾器。 | 共同收尾器可以统一两类导入；FTP 的“结束回调”仍需以实际本地大小和 SHA-256 成功验证作为入队前门槛。现有快照和 activeSources 是进程内状态（:28-29,53-58,102-105），不能承担跨重启幂等。FTP 历史任务使用随机 UUID，且标记 recoverable = false（:72-84）。 |
| 最终本地路径/完整性 | TransferImportFinalizer.kt:55-120 检查源本地文件存在、计算/接收 contentHash、执行 MediaStore/保存目录收尾、产出 finalizedFiles 并登记导入去重。TransferManager.kt:315-342,827-865 为复制流计算内容哈希，完整性设置开启时可做写后校验。 | 云队列只接受最终化成功的记录；需保存文件实际字节数和本地文件 SHA-256，明确验证失败或 hash 为空时不入上传队列。当前完成条件不等于云端可恢复记录已经持久化。 |
| 本地导入 ID / 去重 | data/PixGoDatabase.kt:16-23 的 imported_files 以来源 filePath 为主键并保存旧 hash 字段；transfer_tasks（:26-44）是批次记录。没有独立逐文件导入 ID、Gallery 项目/相册关联或远端照片 ID。IncrementalImportManager.kt:53-66 用来源键和历史 hash 做相机侧增量去重。 | 不扩展/复用文件名去重。新增本地导入记录和云任务记录；采用可重放的本地导入 ID + 大小 + SHA-256；服务端幂等键须由双方 API 契约定义。对“重复相同字节是否代表同一拍摄”的业务语义要由 Gallery 确认。 |
| Room / migration | data/PixGoDatabase.kt:145-167 是 schema 10；di/DatabaseModule.kt:25-105,291-310 有 5→6→7→8→9→10 正向迁移、schema provider 和降级 destructive fallback；历史 schema 5/8/9/10 均存在。 | 方案拟升至 11，新增 Room migration 10→11 并生成 app/schemas/com.pixgo.app.data.PixGoDatabase/11.json；不得改写历史 schema 或改变现有降级策略。需要迁移数据完整性证据。 |
| API / 登录 / 网络 | PixGo 生产源码仍无 Gallery OIDC/API client；现有 HttpURLConnection 面向更新检查。Gallery 已冻结基线为 API 1.0.0，但独立 `codex/photography-native-oidc` worktree 的未提交差异将草案升级到 API 1.1.0：用户级 API 支持 Identity Bearer；原生设备登记后，设备操作需 Bearer + `X-Photography-Device-Id`。 | 客户端仍使用 Guli Identity 原生 Authorization Code + S256 PKCE，不复用桌面登录或配对码。1.1.0 是待审查草案，未合并/发布；实现前需把所用 API 版本与精确请求响应冻结。PixGo client_id/redirect 未登记；UserInfo 仅验证 issuer 用户身份，不证明 token 的 client_id/audience。 |
| 安全凭据 | core/security/KeyStoreManager.kt:46-117,168 提供 AndroidKeyStore AES/GCM；FtpCredentialManager.kt:42-54,73-76,159-182 以单独的 FTP alias 和 DataStore 键保护 FTP 密码；SettingsRepository.kt:22 使用 pixgo_settings。 | 新增独立 Gallery 会话存取层与独立密钥 alias/键，保存经确认所需的 token；不触碰 FTP 凭据键、不存密码/client_secret，不把 access token 解码为 JWT。退出、失效和撤权路径要清除/失效 Gallery 会话但保留本地 FTP 状态。 |
| 后台和队列 | work-runtime-ktx 2.10.0 已在版本目录；TransferHeartbeatScheduler.kt:27-36 只为本地传输心跳排唯一任务，TransferHeartbeatWorker.kt 读取在内存的活动传输队列。transfer_tasks 可恢复 USB 任务，但不是云上传队列。Manifest 已声明两个 dataSync 服务（AndroidManifest.xml:66-74）。 | 云端任务必须以 Room 为事实源、WorkManager 为调度器，按 uploadId 唯一调度，不复用传输心跳 worker；网络失败不能回滚本地导入。长时间用户主动上传需评估 UIDT；自动同步 Worker 要遵守 API 36 配额/前台限制。 |
| UI / 设置 | typed route 在 ui/navigation/Route.kt，页面挂载在 PixGoApp.kt:140-480；Home、Settings、TransferHistory 已有独立入口。SettingsRepository.kt:22,101-116 是 DataStore 设置边界。 | 增加摄影工作台、账号、项目/相册选择、云队列和策略页；继续沿用现有导航/主题/本地化结构。新增“Gallery 自动上传”开关不得与本地“自动同步到系统相册”autoSyncGallery（SettingsRepository.kt:62,107,166）混淆。 |
| 测试与验证 | 当前仓库不存在 app/src/test、app/src/androidTest、tests；docs/BASELINE.md:24-26 和 AGENTS R12 记录测试源码/依赖已按用户决定移除。 | 需求 §7 明确要求迁移、队列/API/恢复和回归测试，与“普通任务不得恢复测试套件”治理边界冲突。提案将测试基础设施恢复作为明确的独立批准工作包；若不批准，就无法声称完成需求中的自动测试项。 |

## 3. 拟议架构与边界

1. 本地链路仍由 USB/FTP 现有实现完成。共同收尾器成功、最终路径确定后，只写入本地完成记录/outbox，不执行网络 IO。
2. 新增 LocalImportRecord 保存逐文件稳定 ID、来源任务/索引、最终文件路径、大小、SHA-256、来源、时间；新增 CloudUploadTask 保存冻结的 account/project/album 目标、服务端 upload/photo ID、状态、重试计数、错误码及时间。对同一 import 的重复事件由唯一约束拦截。
3. 在同一 Room 事务中同时提交现有 imported_files 去重标记与 LocalImportRecord；满足自动上传条件时也一并提交 CloudUploadTask outbox，避免“去重先提交、进程随后死亡、云待办未写入”造成永久漏传。该事务只能在最终化成功且 hash/size 验证通过后开始。文件系统与 Room 无法做单一原子事务，仍需明确“最终文件已落盘但数据库事务未提交”的恢复扫描/重放协议；不能仅依赖回调或进程内集合。
4. 建立独立 core/cloudsync/ API、Repository、Manager、Coordinator、Scheduler、Worker。Worker 每次从数据库重新读取状态和冻结目标；文件读取、长度/hash 和网络流全部在 IO 上下文执行。远端已成功但本地未记账时，按幂等键查询/重放并保存同一 remote_photo_id。
5. 项目/相册切换只影响之后创建的任务；已有任务保持已冻结目标。若项目权限撤销、相册删除或账号过期，原任务停在明确可恢复/需用户处理的状态，不自动改投其他相册。
6. DataStore 存轻量策略（手动/自动/Wi‑Fi、移动网络、RAW、最近项目/相册）；默认建议为“手动”，只有用户明确启用自动并选好目标后才自动排队；不自动回填旧历史照片。Gallery 会话凭据另行加密。
7. WorkManager 网络约束由策略计算，唯一工作名按 cloudUploadId；PAUSED、RETRYING、FAILED 等以 Room 状态为准。Android 14+ 的长时主动传输需比较 WorkManager 前台 worker 与 UIDT；Android 15+ dataSync 服务有 6 小时/24 小时上限，Android 16 长时 WorkManager worker 可能耗尽 JobScheduler 配额。具体选择须在实现前按目标设备和 API 核对官方要求。
8. API 适配只对接双方签字确认的契约；不得让 Android 直连 Gallery/ImgHub 数据库，也不得保存 ImgHub 服务端密钥或服务端长期上传凭证。

## 4. 文件级实施计划（仅在批准后）

| 动作 | 文件 | 预计职责 |
| --- | --- | --- |
| 新增 | app/src/main/java/com/pixgo/app/data/CloudSyncEntities.kt、CloudSyncDao.kt | 本地导入记录、项目/相册选择缓存（若契约需要）、持久化上传任务和状态转换查询。 |
| 修改 | app/src/main/java/com/pixgo/app/data/PixGoDatabase.kt、app/src/main/java/com/pixgo/app/di/DatabaseModule.kt | 注册新 Entity/DAO，Room 10→11 增量迁移、DAO 提供。 |
| 生成 | app/schemas/com.pixgo.app.data.PixGoDatabase/11.json、version-lock.json | 使用 Room 构建生成 schema；更新数据库版本锁/哈希，不递增应用版本，除非另行批准发行。 |
| 修改 | app/src/main/java/com/pixgo/app/core/transfer/TransferImportFinalizer.kt、TransferOrchestrator.kt、FtpImportCoordinator.kt | 仅添加稳定逐文件 import 标识和“最终化成功→持久化本地导入/outbox”窄接缝；不注入网络客户端，不改变现有 USB/FTP 传输算法。 |
| 新增 | app/src/main/java/com/pixgo/app/core/cloudsync/CloudSyncApi.kt、CloudSyncRepository.kt、CloudSyncManager.kt、CloudUploadCoordinator.kt、CloudUploadScheduler.kt、CloudUploadWorker.kt | Gallery API、数据库编排、资格/网络策略、独立持久化上传和重启恢复。类名可按现有模式微调。 |
| 新增 | app/src/main/java/com/pixgo/app/core/security/GallerySessionStore.kt、OIDC 客户端/会话组件；app/src/main/java/com/pixgo/app/di/CloudSyncModule.kt | PixGo 发起的原生 public-client Authorization Code + PKCE、state/nonce、回调校验、token 轮换/退出、与 FTP 隔离的安全存储及 Hilt 注入。使用哪个 OIDC SDK/HTTP 依赖须先完成 R08 评审；具体 Gallery API credential adapter 等桥接契约冻结后实现。 |
| 修改 | app/src/main/java/com/pixgo/app/core/data/SettingsRepository.kt、viewmodel/SettingsViewModel.kt（或新增摄影 ViewModel） | 保存上传策略、RAW/蜂窝开关和最近目标；不复用/覆盖 autoSyncGallery。 |
| 新增/修改 | app/src/main/java/com/pixgo/app/viewmodel/PhotographyViewModel.kt、GalleryAccountViewModel.kt、CloudSyncViewModel.kt；ui/navigation/Route.kt、PixGoApp.kt、ui/screens/HomeScreen.kt；摄影工作台/账号/项目选择/队列/设置页面 | 适配现有 Compose、导航、主题、本地化，保留现有 Home/历史/浏览器链路。 |
| 条件修改 | app/src/main/AndroidManifest.xml、MainActivity.kt、gradle/libs.versions.toml、app/build.gradle.kts | 仅在 OIDC redirect、UIDT/前台服务方案或评审通过的新依赖确有需要时修改；新增权限/依赖先独立评审。 |
| 新增 | docs/integrations/pixgo-gallery-api-contract.md、docs/decisions/ADR-0008-gallery-cloud-sync.md | 只记录已确认的字段/端点/错误码/幂等约定和最终架构决策；契约未签字前不填猜测值。 |
| 独立批准后新增 | app/src/test/...、app/src/androidTest/... 和版本目录中的测试专用依赖 | Room 10→11 migration、导入 outbox、状态机/重试、Mock API、WorkManager 重启恢复及 UI/迁移验证。当前不得无审批恢复。 |

## 5. 开工前必须确认的 Gallery 接口契约

- App OIDC：以 Guli Identity Discovery 为端点来源，核验 issuer/HTTPS 端点；使用 Android public client 的 Authorization Code + S256 PKCE、state、nonce、client authentication none，无 client_secret。Identity 文档列出的 issuer/Discovery 为 `https://auth.guliacer.dpdns.org` 与其标准 discovery 路径；当前 PixGo client_id、精确 redirect URI、最终允许 scopes/是否签发 offline_access refresh token 均未登记/验证。Access token 是 opaque 值；刷新令牌（若实际获发）只送 Identity token endpoint，并以 Android Keystore-backed 加密存储。
- Gallery API 身份桥接（草案已提供，待冻结）：1.1.0 草案支持经 Gallery 固定 Identity issuer 的 UserInfo 验证的 opaque access-token Bearer；用户可访问项目/相册用 Identity Bearer，摄影设备绑定操作还需 `X-Photography-Device-Id`。设备登记草案为 `POST /api/v1/photography/devices/native`，提交稳定安装 UUID、名称、平台、App 版本。设备 ID 不是凭据；撤销后不得由旧 ID 自动复活。此 API 草案不验证 PixGo client_id/audience。仅在 Gallery 负责人将 1.1.0 接口、错误码与 Mock/测试场景确认冻结后将其作为正式客户端契约；不以配对码或 desktop/auth/session 代替 App OIDC。
- 授权资源：项目与相册列表字段、分页、默认相册、权限撤销/删除的错误码；设备注册、相机登记和拍摄会话是否为必需流程及请求字段。
- 上传：初始化、单文件/分片协议、分片大小/上限、签名 URL 有效期、断点续传/状态查询/完成确认接口、最终 remote_photo_id 字段。
- 幂等/错误：由谁生成 idempotency key、唯一范围、重复请求响应、远端成功但响应丢失后的查询方式；可重试与不可重试错误码、429/Retry-After、会话过期处理、上传取消语义。
- 文件策略：JPEG/RAW MIME 与扩展、最大文件大小、校验采用 SHA-256 还是其他字段、相册删除/项目失效时服务端行为。
- 测试环境：Gallery 现有摄影 Mock 是否已支持 API 1.1.0 原生 OIDC Bearer、设备 ID 注册/撤销须逐项核实；另需 Identity 非生产 public client 与精确回调。真实 IdP / ImgHub 联调未执行；不得将生产凭证写进 APK 或仓库。

## 6. 验收与未做事项

- 先通过获批的 Mock API/测试环境验证：USB/FTP 导入原样工作；离线导入不等待网络；本地导入完成后才建待办；上传成功持久化远端 ID；中断、重启、切换目标、撤权、过期、RAW/网络约束可恢复；相同幂等键不会产生重复云端照片。
- Room migration 从 10 升至 11 并核对原数据与新表；Linter/Debug 构建按 PixGo 规则运行；测试范围按批准后的测试包执行；真机/真实相机/Gallery 联调未执行时逐项标明。
- 首阶段不增加云端业务管理、不直连服务端数据库、不删除本地照片、不自动回填旧照片、不修改 Gallery 仓库、不推送、不打正式 Release。
- 用户已确定 App 原生 OIDC 路线。Gallery 1.1.0 桥接目前只是另一个 worktree 的未提交草案；PixGo 代码如按此草案继续，必须在接口负责人确认/冻结后固定契约，并明确 Identity UserInfo 认证不绑定 client_id/audience 的风险接受条件。真实 App 登录还依赖 public client 和精确 redirect 注册。依赖评审、Room 迁移和测试基础设施依项目规则分别处理；未获明确请求不恢复已移除测试套件、不做正式发布/推送，也不修改 Gallery 仓库。

## 7. 执行补充与依赖评审（2026-12-03）

用户已确认按原生 App 内 OIDC + Authorization Code / PKCE 路线继续。此处“App 内登录”指从 PixGo 发起、由 Android 系统浏览器/Custom Tabs 承载的标准原生应用授权；不嵌入 WebView，不使用 desktop/auth/session。实际登录需 Identity 登记 public `client_id` 与精确 redirect URI，缺值时仅构建出“未配置”状态，不请求猜测的客户端身份。

### 依赖评审

| 依赖 | 采用版本 | 替代方案 | 维护/来源 | 许可证 | 安全与 APK 影响 |
| --- | --- | --- | --- | --- | --- |
| `net.openid:appauth` | `0.11.1` | 自行实现 Discovery、state、nonce、S256 PKCE、code exchange、AuthState 刷新和系统浏览器回调 | OpenID Foundation 的 AppAuth-Android；2026-12-03 查询 Maven Central 最新发布元数据为 0.11.1，项目 README/源码用于核对 Android 原生 OAuth/OIDC 流程 | Apache-2.0（Maven Central POM） | 采用成熟实现，避免手写协议状态机；AAR 为 156,668 bytes，含 AndroidX Browser 等依赖，最终 APK 增量以 Release APK 对比为准。 |
| `androidx.hilt:hilt-work` + `androidx.hilt:hilt-compiler` | `1.2.0` | 自定义 WorkerFactory / Hilt EntryPoint；额外维护 WorkManager 初始化与 worker 依赖图 | AndroidX Hilt；Google Maven 官方制品，版本与现有 `hilt-navigation-compose 1.2.0` 对齐 | Apache-2.0 | 仅用于 WorkManager 注入，避免全局 locator；compiler 仅构建时使用，运行时增量以 APK 产物为准。 |

不升级现有工具链，也不增加 HTTP/JSON 大型库；使用已有 Kotlin Serialization 与 `HttpURLConnection` 实现按 OpenAPI 约束的 HTTPS JSON/文件流请求。传输 API 严格不跟随重定向；访问令牌只进入 HTTPS Authorization 头。暂用 Gallery 1.1.0 原生 OIDC 草案作为客户端实现输入，因它仍未从 Gallery worktree 发布/冻结，API 字段必须与其 OpenAPI 逐项对应，不能据此宣称生产契约联调通过。

### 本轮范围及固定边界

- 单模块 `:app`；新增 Gallery 独立凭据存储（专用 Keystore alias + 单独 DataStore），登录会话只存加密后的 AppAuth AuthState；不与 FTP 配置共用。
- 数据库增量至 Room 11：只增加持久化 Gallery 上传任务；保留 Room 10 及历史 schema，提供 10→11 migration/schema。设置和最近项目/相册 ID 放轻量 DataStore。
- 本地导入只在 `TransferImportFinalizer` 成功并确定最终文件路径后尝试写 outbox；云端 enqueue 异常仅告警，不能回滚/阻断 USB 或 FTP 完成本地收尾。网络请求由独立 WorkManager Worker 执行。
- Gallery OpenAPI 1.1.0 草案上传内容只允许 JPEG/PNG/WebP，单张不超过 33,554,432 bytes，且要求活动拍摄会话；因此本轮 RAW 仍保留本机，云队列把 RAW/不支持 MIME 与超限文件标为不可自动上传并显示原因，不发送必然被拒绝的请求。设置提供 RAW 上传意向开关，但只有未来契约实际支持 RAW 时才能生效，不能声称当前已支持云端 RAW。
- Gallery API base URL、OIDC public client ID、精确 redirect URI 当前没有可验证的 PixGo 注册资料。使用非敏感构建配置入口，未配置时明确停在连接提示；不写生产值、不嵌入 client_secret。默认 redirect 仅作为本地开发候选值并在 UI/文档中标记为待 Identity 登记确认。
- 真实 Identity/Gallery/ImgHub 联调、正式 Release、推送和 Gallery 仓库修改不在本轮执行范围；不构造模拟成功结果，不声称协议端到端验收。
