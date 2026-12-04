# 手机显示比例与紧凑布局验收

日期：2026-12-03。分支codex/prepare-feature-baseline，本地未发布。

## 显示基准

仅操作MuMu127.0.0.1:16384，真机a9f38918未操作。上一轮遗留920×1900、460dpi、130%字体、深色设置导致显示放大。本轮最终设置为1320×2868、480dpi、font_scale1.0、亮色，对应约440×956dp。横屏与窄屏检查结束后已恢复此设置，飞行模式保持0；旋转设置未更改。

## 具体修改

- AiRetouchScreen.kt：修图/生图切换并入顶部，API设置保留可访问图标；保留照片、分析、修图与作品三焦点。照片框更紧凑且保持Fit，风格摘要缩略图由76dp调整为52dp，移除重复说明，补充要求初始一行并保留多行输入。
- AiStylePreview.kt：三列可用的方形预览卡片、紧凑标题区域；完整预览限制最大宽度，手机大图限制320dp且使用Fit，横屏图文分栏，说明对比度和固定操作保留。
- 模板选择默认440dp下三列；窄屏/大字体两列、宽面板四列。面板随内容收缩并限制最大高度；当前分类在尺寸变化后保持可见。
- AiGenerationWorkspace.kt：移除输入标题重复，收紧初始提示词高度和内容间距。
- HomeConnectionGuide.kt、StudioComponents.kt：首页宣传区收紧为短标题和必要状态，导入入口改为紧凑图文。

## 实际验证

- 440dp竖屏：六个写真风格三列两排完整展示，婚礼/产品/宠物分类可切换；大图可打开，关闭保留原选择，明确应用更新当前风格，再打开显示保留操作。
- 320dp/130%字体/深色：两列且可滚动，宠物运动分类仍在可见区域，完整预览描述可读，关闭/应用均在屏内。
- 2868×1320横屏：宽面板四列，完整预览左右分栏，关闭/应用均可达；工作台显示三栏布局。
- 使用用户已经导入的010/009两张实际人像照片复核原图/参考图Fit显示；查看AI生图已有作品画布，没有新增AI调用或将其冒充本轮生成。
- 最终Debug包重新安装MuMu成功，设备base.apk哈希与本地最终Debug包一致。最终留在默认比例的写真风格面板。

## 构建与静态检查

- `powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug`：通过，2分22秒，lint错误0、警告105。
- `powershell -NoProfile -File .\scripts\build.ps1 -Mode Release`：通过，2分21秒；lint错误0、警告100，签名/APK门禁通过；release13,420,618字节，约12.80MiB。
- 六十个模板ID、资源和清单一致；全部1024×1024独立WebP可解码，六十张资源哈希在最终release中全部匹配。
- 三语各202个唯一资源键一致；version1.0.1/code2、Room14、依赖目录、Manifest和version-lock与本轮保护快照一致。
- 未恢复测试目录或依赖，不将lint模型任务称作自动测试通过。未改AI请求、迁移或传输逻辑；未重跑真实相机USB、供应商修图或Gallery链路，这些能力边界仍以UI_STUDIO_VALIDATION.md为准。
- git diff --check通过；未提交、推送、打标签或发布。

## 文件与证据

源码位于app/src/main/java/com/pixgo/app/ui，修改五个文件：screens/AiRetouchScreen.kt、screens/AiGenerationWorkspace.kt、screens/HomeConnectionGuide.kt、components/AiStylePreview.kt、components/StudioComponents.kt。计划为.Codex/plans/pixgo-compact-phone-layout.md；同步CHANGELOG与AI_STYLE_PREVIEWS.md。

仓库外证据：C:\Users\Admin\.frago\data\pixgo\20261203-iphone-layout。

- before/：首次写入前快照。
- debug-final.log、release-final.log、final-static-validation.json：最终构建与资源校验。
- portrait-qa.json、responsive-qa.json、final-device-state.json：界面动作、操作边界和最终设置。
- 20-final-real-photo-workspace.png、22-final-delivery-style-grid.png：最终默认比例界面。
- 15/16：窄屏深色；17/18/19：横屏栅格、预览与工作台。
