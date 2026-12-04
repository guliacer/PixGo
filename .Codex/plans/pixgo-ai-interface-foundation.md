# AI 接口基础层实施（2026-12-03）

## 授权与边界
用户要求继续落实已批准的总方案，优先完成每个 AI 接口，UI 后置。本次不改布局，不操作真机，不恢复测试套件，不新增依赖或权限。Gallery 沿用既有契约，服务器冻结/实际联调仍独立验收。

## 实施
- 独立 OpenAI / OpenAI-compatible / Anthropic / Gemini / 自定义 OpenAI 协议 adapter；协议不支持的操作明确返回 UNSUPPORTED，不猜测能力。
- 服务 CRUD/排序/连通性、配置文本/JSON 解析预览后确认、模型 CRUD/排序/独立默认用途和能力证明。
- 文本/视觉分析、真实 SSE 流、独立提示词生成；编辑/文生图/参考生图、参数校验与能力门禁。
- 持久任务查询/取消/显式重试，保留输入哈希、模型/协议/参数/父版本。生成/编辑均只创建新版本。取消和恢复使用共享短状态门闩及事务保护，不重放不确定 POST。
- 作品版本/收藏/最终选定接口，为后续 UI 提供稳定调用边界。

## Room 13→14
ai_jobs 增加 parametersJson（默认 {}）、providerType（默认 OPENAI_COMPATIBLE）、parentAssetId（默认空）、isFinal（默认 false）及 versionRootId（默认空、旧任务回填原图 ID）五列；已有行不删除不重写。版本号 1.0.1/2 不变；保留 13 schema，生成 14 并同步锁。实际 MuMu 覆盖升级对比旧列数据和完整性。

## 验收
Debug/lint、Release/lint/APK 门禁；仓库外协议夹具经 MuMu 验证适配路由/鉴权形状/分析编辑分离/失败取消恢复/生成与版本，错误响应不得泄露密钥。夹具不代表真实 AI 效果。真实供应商配置由用户在应用中保存。

## 验收结果（2026-12-03）
最后参数路由修复后的 Debug/lint 与 Release/lint/签名/版本/体积门禁均通过；MuMu 参考生图参数专项 3 项通过，五类协议和工作流合成夹具共 121 项检查通过。已核验实际升级与输入文件保留、清理临时配置并重装主应用。精确范围、证据和未验证边界见 docs/integrations/AI_INTERFACE_VALIDATION.md；真实供应商与 Gallery 验收未完成，UI 继续后置。
