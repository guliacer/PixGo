# AI 基础接口契约

状态：2026-12-03 的 Android 本地接口；UI 先保留现状。实现位置为 core/ai，不是 App 内新增 HTTP 服务。真实供应商兼容性与效果仍需用户配置服务后验收。

## 服务、配置及模型

| 边界 | 接口 | 行为 |
| --- | --- | --- |
| AiServiceRepository | configuration / current | 读取服务、模型与默认用途，凭据仅有 Keystore 密文 |
| 同上 | saveService | 新增/更新名称、Base URL、密钥、协议和自定义路由；配置变化递增 revision、清除能力证明 |
| 同上 | removeService / toggleService / reorderServices | 删除、启停、排序；删除清除对应默认引用 |
| 同上 | addModels / updateModel / removeModel / reorderModels | 模型批量去重添加、显示名、启停、删除及排序；原始 ID 不改写 |
| 同上 | setDefault / eligibleModels | 独立分析、修图提示词、生图提示词、编辑、生图用途；只选已验证能力的启用模型 |
| AiConfigurationImport | preview / confirm / discard | 解析后预览，确认前不持久化；token 十分钟过期；名称/类型/URL/Key 必须明确，不猜地址或类型 |
| AiModelGateway | discover | 返回候选，不自动添加；处理分页、重复游标与数量边界 |
| 同上 | testConnection | 实际鉴权查询，不把连通当作模型能力证明 |
| 同上 | verify | 实际小图/文本调用；区分 UNVERIFIED、VERIFIED、FAILED、UNSUPPORTED；只保存固定错误码与时间 |
| 同上 | streamText | 经 TEXT + STREAM 证明门禁后返回真实 SSE 增量；取消关闭连接；结束标记立即返回 |

参数能力按 EDIT_PARAMETERS 与 GENERATE_PARAMETERS 分开验证，传入要实测的 AiImageParameters。旧 PARAMETERS 入口等价于生图参数验证。带参考图生图使用实际编辑路由，因此创建、重试和执行均检查编辑参数证明。字段未通过对应操作验证时，任务提交被阻止；验证并不保证所有字段取值都被供应商接受，实际拒绝会记录为失败。

## 协议适配

| 类型 | 模型/文本 | 图像 | 鉴权 |
| --- | --- | --- | --- |
| OPENAI / OPENAI_COMPATIBLE | models、chat/completions、SSE | images/edits multipart、images/generations JSON | Authorization Bearer |
| ANTHROPIC | models 分页、messages、SSE | 图像理解输入；编辑/生图明确 UNSUPPORTED | x-api-key + anthropic-version |
| GEMINI | models 分页、generateContent、streamGenerateContent | inlineData 输入/输出及 imageConfig | x-goog-api-key |
| CUSTOM_OPENAI | 同 OpenAI 协议，四个相对路由可配置 | 同 OpenAI 协议 | Authorization Bearer |

协议类型只决定序列化，不证明某模型支持图片、多图、生图、流式或参数。当前这几类同步协议没有统一的远端任务查询接口，TASK_QUERY 明确 UNSUPPORTED；本地任务查询始终可用。不虚构异步任务 ID，也不轮询不存在的地址。

Base URL 按完整 API 前缀保存，不自动追加 v1/v1beta：例如 OpenAI 类型使用供应商给出的 /v1 前缀，Gemini 使用其 API 版本前缀。每次发送前重验 HTTPS/路由，不只在保存时验证。Debug 仅允许 localhost/127.0.0.1 HTTP 供 MuMu adb reverse；Release 不允许该例外。自定义路由限同一来源的绝对路径，不接受另一个域名、查询、片段、编码或路径穿越。

返回图像 URL 只接受 HTTPS，下载不转发服务鉴权，拒绝重定向。响应/输入/图片像素均有边界；不把供应商原始错误正文保存进任务或日志。

## 持久任务与两阶段编辑

| AiWorkflowRepository 接口 | 契约 |
| --- | --- |
| analyze | 原图 + 最多五张参考图 + 范围 + 指令 + 分析模型；只调用视觉理解，结果含原图/参考/差异/方案及提示词 |
| generatePrompt | 独立提示词模型；可关联已成功分析；只调用文本/视觉接口 |
| savePromptVersion | 保存用户编辑的新提示词版本，不覆盖历史，不调用远端 |
| edit | 显式确认边界，要求成功分析 ID、最终提示词、独立编辑模型和参数；不由分析自动调用 |
| continueEdit | 基于已有成品继续创建编辑分支；沿用作品家族 ID，输入与旧文件不覆盖 |
| generate | 最终提示词、模型、参数及可选参考图；可传已完成生图任务创建同一家族的新版本 |
| jobs / works / observeJob / findJob | 本地实际状态/结果/错误，绝无计时器假进度 |
| cancel | 先记录取消，再取消 WorkManager；与成功注册使用同一状态门闩，已完成作品不被改成取消 |
| retry | 仅失败/已取消任务，由用户显式调用；创建新任务 ID，保留旧历史与输入哈希 |
| recoverLocalResult | 仅对已落盘但注册失败的 SAVE_FAILED 任务做本地重新注册，不调用远端 |
| schedulePending | 恢复未开始任务；旧 RUNNING 仅恢复已落盘结果，否则 FAILED/INTERRUPTED；绝不自动重放可能计费 POST |
| versions / setFinalVersion / setFavorite | 按作品家族取版本；最终版本唯一；收藏保留在统一素材表 |

任务保存模型/服务 revision/协议、输入 ID 和 SHA-256、参考范围、提示词/分析、参数、父任务/父成品、输出素材及时间。输入变化、服务配置变化或能力失效会阻止执行。状态为 PENDING、RUNNING、SUCCEEDED、FAILED、CANCELLED。错误码是稳定、无密钥的字符串。

编辑与生成均每次返回一张图、创建新的私有文件/素材/任务；多张输出通过多个明确的版本任务完成。远端请求不自动重试。结果临时落盘并 fsync/rename 后，素材、关系、项目继承和成功状态在同一 Room 事务注册。取消先获状态门闩时不注册结果；保存先完成时取消不改写成功状态。

## 作品文件接口

AiWorksRepository 提供 works、versions、chooseFinal、favorite、share、comparison、export。share 返回 FileProvider 只读 URI；comparison 接受 2–4 个不同素材，公共原图用缓存副本授权；export 复用现有保存策略，但只把临时副本交给可能移动输入的 publisher。原始 AI 作品文件保留。界面以后负责单图/滑动/并排的具体交互。

## Room 及兼容

13→14 为 ai_jobs 增加 parametersJson、providerType、parentAssetId、isFinal、versionRootId；旧任务家族按原图 ID 回填，其他原字段保持。保留历史 schema；版本锁与 14.json 一致。应用仍为 1.0.1/code 2，不改依赖/权限。

## 验收边界

构建与 MuMu 接口结果见 [AI_INTERFACE_VALIDATION.md](./AI_INTERFACE_VALIDATION.md)。仓库外合成协议夹具仅验证请求、状态、持久化、错误与版本关系，不能作为真实模型兼容性或成像质量通过的证据。完整任务中心的导入/同步汇总、Gallery 服务器契约及网页绑定不由此接口文档宣称完成。
