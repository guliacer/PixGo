# AI 接口实施与验证记录

日期：2026-12-03（Asia/Shanghai）。范围：AI 基础接口与持久工作流；用户要求接口优先，UI 调整后置。本记录不表示摄影平台总方案全部验收。

## 已实现的接口

- 服务与模型：五种协议类型的服务配置、启停、排序、模型发现/去重/显示名、分用途默认模型；配置文本/JSON 先预览再确认；凭据经现有 Keystore 加密。
- 能力验证：文本、视觉、多图、SSE、编辑、生图、参考生图及参数验证；配置修订会使旧证明失效，未验证的能力阻止提交。
- 工作流：分析、独立提示词生成、手动提示词版本、确认后编辑、继续编辑、文生图、参考生图及重新生成。
- 任务：持久查询/订阅、取消、显式重试、新 ID 历史、已落盘结果本地恢复；进程中断不自动重放不确定的远端请求。
- 作品：版本家族、分支、最终选定、收藏、只读分享、2–4 图对比及导出；每次生成独立文件，不覆盖原图或已有成品。

接口逐项契约见 [AI_API_CONTRACT.md](./AI_API_CONTRACT.md)；实现决策见 [ADR-0009](../decisions/ADR-0009-ai-provider-workflow-interfaces.md)。

## 最后一处修复

OpenAI 风格的参考生图实际使用 images/edits。创建、重试和执行现在统一按实际路由选择参数证明：编辑及带参考图生图使用 verifiedEditParameters；无参考文生图使用 verifiedParameters。AiModelGateway.verifyParameters 独立记录 EDIT_PARAMETERS 和 GENERATE_PARAMETERS。

独立只读复核确认三个调用位置与验证/存储一致，未发现这一窄范围内的剩余可证实问题。该复核不代替设备联调。

## 构建和版本门禁

| 命令 | 结果 | 证据文件 |
| --- | --- | --- |
| powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug | 最后修复后通过；assembleDebug + lintDebug，2m14s | debug-gate-verified.log |
| powershell -NoProfile -File .\scripts\build.ps1 -Mode Release | 最后修复后通过；lintRelease + assembleRelease + 签名/版本/体积门禁，2m51s | release-gate-verified.log |
| powershell -NoProfile -File .\scripts\build.ps1 -Mode Lock | 通过；PixGo 1.0.1/code 2，Room 14 | 本轮命令输出与 version-lock.json |
| git diff --check | 通过；Git 仅提示既有 LF/CRLF 配置差异 | 本轮命令输出 |

lint 报告为 0 个 Error/Fatal；Debug 71 个 Warning、Release 66 个 Warning，未以通过门禁宣称零警告。AI 目录中为一处 UseKtx 建议，其余警告分布于当前工程的资源、兼容/依赖等位置，本轮未扩散修改范围。

最新本地 release 产物：app/build/outputs/apk/release/pixgo-1.0.1.apk，9075394 字节（8.65 MiB）；SHA-256：f78d18b614de1eb48ea53d2d7daa1d7eb2a12781a5cc6679c5c4340b33b5e4e2。已签名、非 debuggable，R8/资源压缩构建通过。checksums.txt 与产物同步。未创建 commit/tag，未推送或发布。

## MuMu 协议与工作流验证

只操作 MuMu 127.0.0.1:16384，未操作用户真机。仓库外临时 instrumentation harness 通过反射调用实际 Hilt repository、gateway 与 WorkManager；未恢复项目 JVM/仪器化/E2E 目录或测试依赖。网络对端为本机合成协议夹具，图片为固定色块，不是真实 AI 供应商或成像效果。

| 场景 | 结果 | 证据 |
| --- | --- | --- |
| 五类协议、鉴权、分页、模型/服务/导入配置、能力/默认用途 | 83 项检查通过 | contracts-run.log |
| 分析→独立提示词→手改版本→编辑→分支；生图→再生成；收藏/最终版本/分享/对比/导出 | 15 项检查通过 | workflow-run.log |
| 无效配置、启停、发送时 URL 复验、未验证能力门禁、真实流增量及凭据变更证明失效 | 8 项检查通过 | guardrails-run.log |
| 无参考生图参数证明隔离；参考生图使用编辑参数证明并保存新结果 | 3 项检查通过 | parameterroute-run.log |
| HTTP 500、显式新任务重试、无效图片、HTTP 结果 URL 拒绝 | 各场景通过；未请求拒绝的结果 URL，未持久化供应商错误正文 | fail/retry/invalidimage/badurl-run.log |
| 不完整 SSE、完成标记后对端不关连接 | 拒绝不完整响应；完成标记后约 757 ms 返回，未等待对端 20 秒关闭 | streamfail/streamkeep-run.log |
| 取消与进程重启 | CANCELLED 不被结果覆盖；旧 RUNNING 转 FAILED/INTERRUPTED；恢复前后请求数均为 69，未重放 | cancel/recover-run.log、restart-no-replay.json |

上述阶段共 121 项检查（不含清理检查），最终夹具记录 71 次请求，鉴权形状全部正确。后续参数路由和流门禁验证增加请求数，不影响单独的重启无重放对比。

## 数据完整性

- 实际 MuMu Room 13→14 覆盖升级，integrity_check 为 ok；2009 条既有素材及文件记录保留，非 AI 表旧行保持，6 个旧 AI 任务 ID 与旧字段保留。五个新列存在，历史 schema 及迁移路径保留。
- 最终工作流快照新增 14 个任务、6 个输出素材；任务包含成功、预期失败、取消和中断，不把错误场景计作 AI 成功。
- 最终 integrity_check 为 ok；6 个新输出的数据库 SHA-256 与实际落盘文件及夹具图片匹配。分析阶段仅出现文本/视觉请求，没有自动编辑或生图请求。
- 两张输入原件在最终文件哈希复核中未变化。模型、参数、参考、父成品、版本家族及最终选定已核对；导出后私有作品仍可分享读取。
- 凭据检查未发现明文夹具 key；任务未保存夹具错误正文或 key。验证后移除临时 AI 服务和默认用途，清理后 DataStore 中不含夹具服务名。

## 环境收尾与证据

仓库外证据根目录：C:\Users\Admin\.frago\data\pixgo\20261203-ai-interfaces。

最终结果包括 verified-qa-summary.json、room14-migration-result.json、workflow-db-verified-result.json、verified-file-digests.txt、verified-workflow-db/ 和 credential-storage-after-cleanup.json。升级前后快照及所有场景日志保留于同目录。

仪器化验证后已使用 --no-incremental -r -t 重新安装最新主应用 debug APK，保留数据；临时 com.pixgo.interfaceqa APK 已移除，夹具端口反向映射及本机协议夹具进程已移除。MuMu 主应用已启动并确认前台 MainActivity，AndroidRuntime 错误抓取未见崩溃。合成作品/任务保留在该 QA 模拟器供追溯；它们不是用户真实 AI 作品。

## 未验证及后续边界

- 未配置真实供应商凭据，未执行真实模型的画质、计费、限流或所有参数值兼容性验证。五种协议类型通过合成夹具不代表每个服务/模型均支持全部能力。
- Anthropic 适配器的编辑/生图及当前同步协议的远端 TASK_QUERY 明确 UNSUPPORTED；本地任务查询可用。负面提示词、seed 等字段不因数据类型存在就宣称协议支持。
- 当前 UI 仅保留既有入口，新接口未全部暴露；智能/专业生图交互、布局与视觉改造后置。统一导入/同步/AI 任务汇总、高级格式/分辨率与批量导出不在本次完成范围。
- Gallery 契约冻结、原生 OIDC 注册与真实上传联调仍是外部前置；不新增猜测端点，不宣称线上 Gallery 同步通过。
- 本轮未复测实际相机 USB/Sony/RAW 链路，也未操作真机；该验证继续保留为总方案验收项。
