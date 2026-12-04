# PixGo 整体重构方案（待确认）

日期：2026-12-04。范围：W:/PixGo。状态：方案草稿，尚未实施生产代码重构。

基线提交：f7724e81891a25655f431f37acb8f4cf6f5e11e1。已推送回滚标签：checkpoint/pre-refactor-20261204。方案分支：codex/project-refactor。

## 目标

以 checkpoint/pre-refactor-20261204 为独立回滚点，分阶段整理当前 Android 摄影工作台。保留 USB/FTP 导入、素材、AI 修图/生图、作品与 Gallery 的现有行为，降低导航和大文件的维护成本，统一高频页面的操作与状态反馈。整体重构不等于改技术栈、重写数据库或增加新产品功能。

## 当前问题与影响

| 问题 | 当前源码依据 | 影响 |
| --- | --- | --- |
| 导航同时承接页面装配、连接状态与跨页任务衔接 | ui/navigation/PixGoApp.kt 注册 21 个路由并集中处理多个工作流 | 改某一模块时容易影响返回、主导航恢复和连接后跳转 |
| 媒体浏览与设备通信存在大文件 | UsbMtpClient.kt 4063 行、PhotoPreviewLoader.kt 1941 行、TransferMediaGallery.kt 1797 行、FileBrowserScreen.kt 1751 行 | 职责边界难检查；UI 调整和设备兼容修复需要同时理解较大上下文。行数本身不是运行时缺陷证据 |
| 相机浏览、本地素材和作品有相似操作、不同业务语义 | 资产全屏查看层与独立照片查看器并存；作品复用素材页的 AI 来源筛选 | 直接合并可能损坏原图读取、删除对象或作品版本关系，应先定义共同交互与来源差异 |
| AI、设置和应用辅助入口需要统一层级 | 双工作区、API 草稿、两类模型、多个设置弹窗 | 需保留最新简化决定，避免重构恢复旧能力验证门槛或改变保存语义 |
| 工程文档存在历史基线差异 | 部分 2026-12-02 文档仍写 Room 10；当前源码和锁文件均为 Room 14 | 接手者可能误回退已实施能力，需区分历史记录与现行事实 |

## 固定边界

- 应用维持 1.0.1 / code 2，Room 14；本方案不修改依赖目录、SDK、权限、包名、签名、数据库 schema 或既有发行标签。
- 保留三语、Material3、主题色/圆角/深浅模式、PixGoTestTags、无障碍语义与触感；保留原图、作品不可变版本、最终版本、历史、项目和加密凭据。
- 保留保存目录与系统相册同步的独立含义；保留仅清记录与实际删文件的区别；保留素材网格 2–6 列及固定 2/4/6 刻度。
- API 侧只向用户展示文本/图像两类模型；草稿查询后统一保存；不恢复额外付费预验证，不猜测 Gallery 端点，不为 UI 验证调用收费模型。
- 不恢复已移除的测试目录、测试专用依赖或 E2E 套件。验证采用实际构建、lint、静态契约核对与必要设备人工验证；未执行范围单独记录。

## 分阶段实施

### 第一阶段：导航与页面装配

问题：21 个路由及跨页回调集中，业务分组不清。

动作：读取 Route.kt、PixGoApp.kt 和各入口 ViewModel 后，按相机导入、素材作品、AI、设置辅助分组提取路由注册与页面装配；仅将可独立的局部装配移到相邻导航文件，连接状态协调仍保持单一来源。保留全部 Serializable 路由类型和参数，不改变已有任务入口和外部通知路由。

范围：app/src/main/java/com/pixgo/app/ui/navigation/；必要时只调整受影响 Screen 的回调参数。

完成标准：21 个路由保持可定位；五个一级入口、子页返回、主导航状态恢复、照片返回和通知进入 FTP/历史的行为与基线一致；Debug 构建和 lint 通过；设备验证前明确列出未验证项。

### 第二阶段：媒体浏览与查看

问题：相机浏览、FTP/历史画廊和资产查看有重复结构，但文件来源与操作对象不同。

动作：先画出文件来源、可用操作和删除语义对照，再拆分 FileBrowserScreen、TransferMediaGallery、AssetLibraryScreen、AssetPhotoViewer 与 PhotoViewer 附属组件。只提取确实共用的工具栏、状态和展示组件，不强行合并两个查看器的数据会话。保持缩略图加载、原图获取、缩放/翻页和滚动状态的现有职责。

范围：ui/screens/ 的对应媒体文件、ui/components/；必要时局部整理对应 ViewModel 的 UI 映射，不改文件落盘协议。

完成标准：相机/本地/AI 输出的预览与操作来源可区分；筛选、网格/列表/瀑布流、2–6 列滑杆、收藏、项目、大图和 EXIF 不丢失；清记录不删文件；窄屏、大字体、横屏与深色下主要操作可达；Debug 构建和 lint 通过。

### 第三阶段：AI 与设置工作区

问题：复杂工作区和多个附属面板的状态与视觉职责仍需拆清。

动作：按照片与风格、分析、提示词与作品，以及生图创作/结果/历史提取界面组件与局部状态；统一加载、空、失败、取消与重试表达。按连接传输、外观和应用维护整理设置组件。API 配置沿用草稿统一保存与两类模型，不改变密钥保护、真实任务提交和历史版本协议。

范围：AiRetouchScreen、AiGenerationWorkspace、AiSettingsScreen、AiModelConfigurationComponents、SettingsScreen 及对应 ui/components 文件；ViewModel 只做必要的状态边界整理。

完成标准：原图与五张参考图、参考范围、六十风格示意、四段分析、提示词版本、独立成品与最终标记、2–4 图比较、系统保存/分享保留；切换工作区或模型配置不丢草稿；无额外网络或付费请求；Debug 构建和 lint 通过。

### 第四阶段：传输与预览核心

问题：USB/MTP、预览和传输中的大文件让兼容性修改成本较高，且属于高风险行为路径。

动作：逐个检查 UsbMtpClient、PhotoPreviewLoader、TransferManager、FileSaveHelper 和相关调用。只先提取无状态的协议解析、尺寸/格式判断、纯映射或文件职责；保持 USB 会话、串行 IO、权限、重连、取消、资源释放、完整性校验与落盘协调的原有顺序。不在缺设备证据时重写传输状态机或并发策略。

范围：core/connection/usb/、core/file/、core/transfer/ 的已审查局部文件；不跨模块整体搬迁。

完成标准：输入输出、异常映射、调度线程和资源关闭职责有对照记录；Debug 与 Baseline 通过；涉及行为变化时取得相机/发送端验证，缺少设备则该行为验收保持未完成，不能以编译通过替代。

### 第五阶段：现行文档与整体验收

问题：重构完成后，页面说明、架构职责和历史记录容易互相覆盖。

动作：更新现行架构说明和可追溯 ADR；历史验收记录保留日期，不改写成新结果。同步现行基线与开发状态中的失效描述；若调整治理规则，单独说明新增、删除或收紧内容。三语用户文档只在用户行为实际变化时同步更新。

范围：docs/、PROJECT_DEVELOPMENT_PLAN.md、必要的 README 三语说明；AGENTS/CLAUDE 治理改动单独评审。

完成标准：五个一级入口和 21 个路由逐项有结果；Debug 构建、lint、Release 构建与 APK 门禁通过；版本与 schema 锁一致；相机、FTP、AI、Gallery 的实测与未实测明确区分；各阶段都有独立提交和可追溯回滚点。

## 验证入口

在 W:/PixGo 工作目录，使用项目现有命令执行路径运行：

- powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Lock
- powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Debug
- powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Baseline
- powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Release

每阶段只跑贴近实际改动的检查；不把没有测试的 Gradle test 空任务计为验证。设备使用和付费远端请求不在本方案草稿阶段执行。

## 回滚与交付方式

重构从独立 codex/project-refactor 分支开始，checkpoint/pre-refactor-20261204 保持不动。每阶段先验证，再形成独立提交；在确认之前，本分支仅保存方案，不改生产代码。需比对旧行为时从标签新建恢复分支，不覆盖后续提交，不自动卸载应用或回退手机数据。

## 待确认的具体决定

按以上五阶段实施，以保留现有行为和数据的结构整理为主；不包含全面换皮、技术栈替换、新增依赖/权限、数据库变更或新产品功能。此确认依据 AGENTS.md R02 的要求，不影响已授权的当前版本提交、标签与 GitHub 推送。
