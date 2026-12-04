# AI 修图工作台视觉与交互验收

日期：2026-12-04；本地实现，未发布。本文依据本轮早先保存的实际构建和 MuMu 证据补齐记录，不将其表述为本次照片查看器修改后重新进行的 AI 链路测试。

## 已实施

- 轻量修图/生图切换、三阶段文字导航与短下划线；照片素材、风格、补充要求形成连续操作区。
- 原图/参考图等宽 4:5 展示；打开完整照片，直接替换参考图并保持参考位置与参考范围。
- 风格摘要包含预览、名称和方向；补充要求聚焦展开，照片分析入口固定在底栏上方。
- 模板面板固定标题、关闭与分类栏，独立滚动图库。预览关闭保留选择，明确应用后更新风格，清除模板使用轻量操作。

## MuMu 实际验收

仅使用 `127.0.0.1:16384`，未操作真机。原始证据位于 `C:\Users\Admin\.frago\data\pixgo\20261204-ai-workspace-refinement`。

- 默认 1320×2868、480dpi、100% 字体：固定分析入口在滚动前后位置一致；照片阶段可进入分析与作品阶段，没有发起分析请求。
- 用户已导入的 010/009 真实照片可打开完整预览；将参考图 009 替换为 008，原图及参考范围保持不变。
- 关闭模板预览保留电影情绪；应用法式复古后关闭面板，原图、参考图及补充要求保持不变。
- 横屏：风格预览关闭与应用操作可达；320dp、130% 字体、深色：十类风格均可到达，模板库滚动和工作台分析入口可用。
- 最终恢复 1320×2868、480dpi、font_scale 1.0、亮色；已清理验收输入，未修改原始照片。

## 保存的构建结果

- `powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug` 与 `-Mode Release` 均通过；对应 assemble/lint 及 Release 签名、体积门禁通过。
- 当时 Debug lint 0 错误、106 警告；Release lint 0 错误、101 警告。没有将 lint 模型任务算作自动测试。
- 最终 Release 13,438,306 字节；MuMu 安装的 Debug 哈希与当时本地最终包一致。精确哈希见该证据目录的 `final-validation.json`。
- 三语工作台资源键各 209 个且一致；60 张内置风格预览保持。版本 1.0.1/code 2、Room 14、依赖、权限、主题和模型目录与保护快照一致。

## 尚未验收的范围

输入聚焦展开与输入内容保留已验证，但 MuMu 的搜狗输入法仅报告 mInputShown=true，未渲染可见软件键盘；软件键盘实际遮挡仍未验收。未重跑供应商分析/修图、生图、真实相机 USB、FTP 或 Gallery 全链路，也未进行迁移或真机验收。

关联方案：`.Codex/plans/pixgo-ai-workspace-visual-hierarchy.md`。依据包括 `portrait-qa.json`、`reference-qa.json`、`style-state-qa.json`、`stage-navigation-qa.json`、`landscape-qa.json`、`narrow-qa.json`、`photo-preview-qa.json`、`final-validation.json`。未恢复测试目录或测试依赖，未提交、推送、打标签或发布。
