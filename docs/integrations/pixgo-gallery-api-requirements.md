# PixGo × 素言画廊：Android 对接接口需求清单

**状态**：PixGo 已确定 App 发起的 Guli Identity 原生 OIDC Authorization Code + PKCE。Gallery 独立 worktree 中出现 API 1.1.0 原生 OIDC 接入草案（未提交/未合并），其身份桥接已可审查；契约冻结、PixGo public client 注册及真实联调仍待确认。本文是需求清单，不是 API 契约。
**日期**：2026-12-02
**范围**：PixGo Android 摄影采集客户端的身份认证、项目/相册读取、设备/拍摄会话（如必需）及照片上传。

> 本文不定义 URL、HTTP 方法、字段名、鉴权头、错误码、分片参数或幂等键格式。收到并确认正式契约前，客户端不得据此猜测接口或连接生产服务。

## 1. 已核查的对接边界

- PixGo 保持单模块 `:app`，USB/FTP 完成本地文件收尾后再交由独立同步层处理；Gallery 网络失败不得阻塞本地导入。
- PixGo 不连接 Gallery/ImgHub 数据库，不内置 ImgHub 永久密钥或服务端上传凭据。
- PixGo 现有本地功能凭据与 Gallery 会话相互隔离；退出 Gallery 不改变 FTP 凭据。
- PixGo 采用 App 发起的 Guli Identity 原生 OIDC 公共客户端流程，不采用 Gallery 网页预登录+配对码作为 App 登录。Gallery 0.2.55 / API 1.0.0 是当前冻结基线；另一个独立 Gallery worktree 有未提交的 0.2.56 / API 1.1.0 原生 OIDC 草案，新增 OIDC Identity Bearer 与安装设备 UUID 绑定。该草案尚未合并/部署，其 UserInfo 校验也不证明 token 的 client_id/audience。本文未验证线上 Discovery、PixGo client 注册、真实 IdP 或 ImgHub 链路。

## 2. Gallery 侧需提交并确认的契约

### 2.1 OIDC 与 Gallery 会话

| 项目 | Gallery 需确认的内容 | 当前状态 |
| --- | --- | --- |
| Identity issuer | 精确 issuer 与 Discovery 地址；是否允许 PixGo Android public client | Identity 部署文档列为 `https://auth.guliacer.dpdns.org` 与其 `/.well-known/openid-configuration`；需服务负责人确认 PixGo 登记及线上 Discovery 的 issuer/HTTPS 端点一致性 |
| 客户端登记 | public `client_id`、允许的 grant/response type、强制 PKCE 方法、登记的 Android redirect URI | 未提供 |
| 授权参数 | scopes、audience/resource（如需）、登录入口及其用途 | Identity 文档说明支持 `openid`、`email`、`profile`、`offline_access`；PixGo 最小 scope、audience/resource 与测试租户仍需确认；refresh token 需求纳入离线持久登录设计 |
| 回调安全 | App Link 或自定义 URI 的精确登记值、PKCE/state/nonce 校验责任及错误回调行为 | 未提供 |
| Token 语义 | access/refresh token 类型、受众、有效期、续期/撤销/退出语义；不得要求客户端将不透明 access token 解码为 JWT | 未提供 |
| Gallery 身份/API 凭据桥接 | Gallery 明确支持 PixGo 原生 OIDC 登录后读取摄影资源的凭据类型、身份映射以及设备绑定规则 | API 1.1.0 未提交草案提供 Identity Bearer/UserInfo 验证与 `X-Photography-Device-Id`；尚未冻结，也不绑定 client_id/audience |
| 重新授权 | 过期、撤权、账号禁用、Identity 不可达时的稳定错误语义与恢复要求 | 未提供 |

PixGo 的认证选择已固定为 App 发起的原生移动端公共客户端 Authorization Code + S256 PKCE，使用 `state`、`nonce` 和 `client authentication = none`，不得加入 `client_secret`。Identity access token 按不透明凭据处理，不能由客户端按 JWT 解码。Gallery 1.1.0 未提交草案定义了 UserInfo 验证和设备 ID 绑定：项目/相册用户接口使用 Identity Bearer；设备绑定操作同时发送 `X-Photography-Device-Id`，请求仍携带当前 Identity Bearer；设备 ID 不是凭据。该草案仍需确认/冻结，并明确 UserInfo 无法证明 PixGo client_id/audience。不得把配对码流程当作替代登录，也不得未经确认复用 `desktop/auth/session`。

### 2.2 摄影项目与相册

请提供读取当前用户可访问项目和项目相册的正式契约，并确认：

- 项目与相册的稳定 ID、展示名称、状态和归属字段。
- 分页/排序、空结果和默认相册语义。
- 只读权限、权限撤销、项目归档/删除、相册删除时的响应状态与稳定错误码。
- 上传前是否必须校验目标仍有效；若需要，给出正式检查方式。
- 切换当前项目/相册只影响新建任务。已创建的上传任务保留创建时冻结的 project/album ID，不由服务端或客户端静默改投。

### 2.3 设备、相机与拍摄会话

请逐项标明“必需/可选/不支持”，并对必需流程给出接口与数据定义：

- 手机设备注册、设备身份稳定性、重复注册/换机/注销语义。
- 相机登记：型号、序列号等字段是否必需；应避免上传不必要的设备个人信息。
- 拍摄会话创建、续期、关闭及照片与会话关联规则。
- 项目/相册选择能否直接用于照片上传，还是必须先完成以上步骤。

若以上均非照片上传前置条件，请明确声明可省略。

### 2.4 照片上传和远端确认

请给出完整、可机器校验的上传契约，包含：

1. 初始化请求/响应及服务端 `upload_id` 的含义和生命周期。
2. 上传方式：单请求或分片；分片大小、顺序、并发、重试、校验与最大文件大小。
3. 文件元数据字段：原始文件名是否需要、MIME/格式、字节数、SHA-256、项目/相册/会话关联字段。
4. 目标存储上传能力由 Gallery 提供；客户端不得获得 ImgHub 服务端密钥或长期上传凭证。若使用短期签名 URL，请定义有效期、允许方法/头、是否可续签以及重定向约束。
5. 完成上传请求、服务端内容校验、最终入库确认条件，以及最终稳定 `remote_photo_id` 字段。
6. 查询上传状态/恢复中断分片/确认完成的正式接口；服务端已接收但客户端未收到响应时，必须能安全查询或幂等重放。
7. 上传取消、未完成会话过期和孤儿文件清理语义。

### 2.5 幂等与重复请求

请明确：

- 幂等键由客户端或服务端生成，唯一范围（账号、项目、相册或 upload session）和保留时长。
- 请求超时后使用何种键/查询操作继续；同键同内容和同键不同内容分别如何响应。
- 同一文件是否允许在不同相册形成两张照片；同一 `local_import_id` 重试是否必须返回同一云端照片。
- Gallery 如何处理远端完成、客户端未记账、应用重启后重复提交的窗口。
- 是否使用 `(local_import_id, file_size, sha256)` 作为业务去重输入；若不采用，需给出双方认可的等价规则。

不得仅按文件名去重，也不得由客户端自行假定“字节相同即同一拍摄”。

### 2.6 文件类型与错误语义

请确认 JPEG、RAW 各格式/扩展名、MIME、最大单文件字节数、SHA-256 规则及是否保留原始字节/EXIF。错误契约至少应区分：

- 未认证、token 过期/撤销、权限不足。
- 项目失效、相册失效/删除、设备/会话前置条件缺失。
- 文件格式不支持、超限、长度/摘要不匹配。
- 幂等冲突、上传会话过期、分片冲突。
- 限流（包括 `Retry-After` 语义）、服务端暂时故障、不可重试业务失败。

每种错误须提供稳定机器码、HTTP 状态、是否可重试、建议退避/重新授权动作以及可向用户展示的非敏感消息。响应不得包含服务端秘密或要求 App 记录 token。

## 3. Mock / 测试环境交付

为满足 PixGo 不依赖 Gallery 生产上线即可完成端到端同步验证，请 Gallery 侧提供：

- 经确认的 OpenAPI/等价契约与版本号，及可导入的成功/失败响应夹具。
- 可本地运行的 Mock Server 或隔离测试环境，能够模拟 OIDC Discovery/回调/token 生命周期（使用测试账号/假令牌，不含生产凭据）。
- 项目、相册、照片初始化/分片/完成/状态查询的完整成功链路。
- 超时、断网、429、5xx、token 过期、权限撤销、目标删除、摘要不匹配、部分分片缺失、服务端成功但客户端响应丢失等可控场景。
- 明确的模拟幂等规则，使重复触发与应用重启后恢复可验证为同一个 `remote_photo_id`。

Mock 契约需与正式 API 契约同源或具备自动一致性校验；单纯在 App 内伪造成功结果不能证明 API 联调兼容性。

## 4. 明确不向 PixGo 提供的内容

- Gallery 或 ImgHub 数据库连接地址、账号、密码或 SQL 凭据。
- ImgHub 服务端永久密钥、长期上传令牌或具有管理权限的凭据。
- 生产用户 token、生产测试账号密码或带认证信息的 URL。
- 未确认的端点、字段、错误码、权限范围或签名 URL 规则。

## 5. PixGo 接收/冻结清单

Gallery 接口负责人确认并交付以下内容后，PixGo 才能冻结认证/API 对接并进入真实 Gallery 登录与同步联调：

- [ ] PixGo 原生 OIDC Android public client 与精确 redirect 注册资料。
- [ ] Gallery 负责人确认并冻结 1.1.0 身份桥接/设备 UUID 契约，明确是否接受 token 不绑定 PixGo client_id/audience；项目/相册、照片上传全链路的版本化契约。
- [ ] 幂等、重试、错误码、文件约束和远端 ID 语义。
- [ ] 可运行 Mock/测试环境及非生产测试账户配置方式。
- [ ] 对设备注册、相机登记、拍摄会话是否必需的明确答复。
- [ ] Gallery 产品/API 负责人确认记录与契约日期/版本。

收到上述资料后，将已确认接口另存为 `docs/integrations/pixgo-gallery-api-contract.md`；本文继续作为需求追踪清单，不以本文替代正式契约。
