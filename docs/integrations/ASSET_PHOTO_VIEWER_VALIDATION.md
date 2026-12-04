# 素材与作品照片查看器验收

日期：2026-12-04；分支 `codex/prepare-feature-baseline`，本地实现，未提交或发布。

## 最终行为

- 素材与作品共用完整照片查看器，复用现有 ViewerPage 的图像渲染、缩放和平移。预览使用受控尺寸、支持方向信息的 PhotoPreviewLoader，不将网格缩略图当成看图预览。
- 文件详情属于同一窗口的布局，打开后照片继续显示；去掉再次展开，直接展示当前已知的尺寸、格式、大小、完整名称、来源、目录、拍摄时间/哈希（有值时）、项目与原文件入口。长内容可独立滚动。
- 点击文件名称复制完整名称并显示反馈；点击文件位置调用系统文件管理器打开父目录。支持主存储路径、标准 SD 卡路径与外部存储文档 URI；没有可处理程序或不支持的位置显示可恢复提示，不新增权限。
- 以实际窗口可用尺寸决定布局：宽度至少 720dp，或至少 600dp 且宽大于高时，自动显示左侧照片和右侧完整信息。首次进入宽布局自动展开详情；右栏宽度为窗口的 36%，限制 280–400dp。缩窄后恢复上下布局，当前照片保留；关闭详情后照片占满可用区域。
- 翻页、缩略图、收藏、归档及 AI 修图入口保留；当前浏览会话不会因收藏/项目筛选变化被关闭。作品查看器仅在作品列表内翻页。
- 从查看器进入修图后，点击素材底栏会直接返回已有素材父页面，避免恢复到刚才的修图子页。
- 状态/导航栏采用可恢复的沉浸处理；不再设置覆盖照片的窗口背景。MuMu 强制显示的 72px 不透明 caption 标题栏仍由模拟器系统绘制，与应用照片内容不同。

## 构建和安装

- `powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug`：通过，2分30秒，包含 assembleDebug 与 lintDebug。
- `powershell -NoProfile -File .\scripts\build.ps1 -Mode Release`：通过，2分59秒，包含 lintRelease、assembleRelease 与 APK 门禁。签名校验通过，Release 13,474,734 字节，约 12.85MiB。
- Debug lint：0 Fatal、0 Error、106 Warning；Release lint：0 Fatal、0 Error、101 Warning。未新增测试目录或依赖，不把 lint 模型任务算作自动测试。
- 最终 Debug 使用 `C:\Android\adb.exe -s 127.0.0.1:16384 install -r -t app\build\outputs\apk\debug\app-debug.apk` 覆盖安装成功，保留数据；设备安装包 SHA-256 与本地最终包相同。
- 新增查看器三语资源键各 22 个且一致；版本 1.0.1/code 2、Room 14、依赖、Manifest、主题与版本锁均和本轮保护快照一致。

## 最终安装包 MuMu 实测

仅操作 `127.0.0.1:16384`，未操作用户真机。

| 场景 | 实际结果 |
| --- | --- |
| 1320×2868 / 480dpi / 100%字体 | 上方显示真实照片，下方默认完整信息；没有更多信息按钮 |
| 2868×1320 横屏 | 自动左右分栏；照片区与信息区不重叠，照片与当前序号保持 |
| 2400×3000 宽窗口 | 自动左右分栏；点缩略图后照片与右侧完整名称同步更新；关闭信息后照片宽度扩展至整个窗口 |
| 960×2100 / 480dpi / 130%字体 / 深色 | 自动恢复上下布局；照片保持可见，信息可滚动至文件位置与原文件操作 |
| 文件位置 | 系统 Files 打开 `/storage/emulated/0/Pictures/Photo`；返回后同一照片与详情保留 |
| 文件名称 | 将复制内容粘贴到素材搜索，完整 009.webp 中文文件名精确匹配；随后清空验收搜索 |
| 手势 | 最终包双指缩放至 233%、双击至 250%，缩放时可平移，返回复位；单击隐藏工具，返回恢复 |
| 修图与返回 | 当前 010.webp 照片带入修图，点击素材底栏返回素材库；没有发起分析或生图请求 |
| 作品查看 | 列表与查看器均为 10 件作品，没有混入 2282 项素材浏览会话 |
| 稳定性 | 最终安装后的 crash buffer 未发现 PixGo 崩溃；退出查看器返回正常主窗口 |

本轮早先 Debug 还实测了横滑翻页、收藏开关恢复、归档未归档后保持当前照片，以及打开原文件。最终包补充复核了上述布局、手势、复制、目录与导航，不以旧包截图代替这些验收。

最终已恢复 1320×2868、480dpi、font_scale 1.0、亮色，飞行模式仍为 0；留在用户真实 009.webp 照片与完整信息页面。没有改动原始照片。

## 修改文件

- `app/src/main/java/com/pixgo/app/ui/screens/AssetPhotoViewer.kt`：查看器、完整详情、自适应分栏、复制反馈与窗口栏恢复。
- `app/src/main/java/com/pixgo/app/ui/screens/AssetLibraryScreen.kt`：替换旧详情弹窗、接入查看器与目录事件、作品范围。
- `app/src/main/java/com/pixgo/app/ui/screens/PhotoViewerScreen.kt`：共享 ViewerPage，补充可选双击回调，保留原入口默认行为。
- `app/src/main/java/com/pixgo/app/viewmodel/AssetLibraryViewModel.kt`：受控预览、解析最新素材、项目变更保留查看状态。
- `app/src/main/java/com/pixgo/app/core/file/AssetFileLocation.kt`：父目录 URI 解析及系统文件管理器跳转。
- `app/src/main/java/com/pixgo/app/ui/navigation/PixGoApp.kt`：目录事件与素材父页返回。
- `app/src/main/java/com/pixgo/app/ui/test/PixGoTestTags.kt`：集中查看器控件和缩略图标识。
- `app/src/main/res/values/asset_viewer.xml`、`values-en/asset_viewer.xml`、`values-ja/asset_viewer.xml`：三语文案，移除折叠详情的废弃资源。
- `.Codex/plans/pixgo-asset-photo-viewer.md`、本记录与 `CHANGELOG.md`。

另补齐此前 AI 工作台记录 `AI_WORKSPACE_HIERARCHY_VALIDATION.md` 与对应计划状态；其历史软件键盘实显遮挡仍未验收，没有将此前 AI 供应商或相机结果算作本轮新测试。

## 边界和证据

本轮按窗口尺寸适配，没有物理铰链双屏/折叠设备，未执行铰链遮挡与跨物理屏幕测试。未重跑真实相机 USB、FTP、供应商 AI、Gallery 全链路或数据库迁移；没有修改依赖、权限、数据库、模型配置或版本。无提交、推送、打标签或发布。

仓库外证据：`C:\Users\Admin\.frago\data\pixgo\20261204-asset-photo-viewer`。

- `debug-accepted.log`、`release-accepted.log`、`final-static-validation.json`、`accepted-source-hashes.json`：最终构建和保护文件核对。
- `accepted-navigation-qa.json`、`accepted-information-qa.json`、`accepted-gestures-qa.json`、`split-device-qa.json`、`final-device-state.json`：最终包动作、布局边界和安装一致性。
- `30-wide-auto-split.png`、`31-wide-portrait-split.png`、`32-wide-photo-only.png`、`33-narrow-large-font-details.png`、`34-narrow-details-scroll.png`：自适应实测。
- `36-accepted-folder-jump.png`、`37-accepted-copied-name.png`、`39-final-delivery-details.png`：目录、复制与最终照片信息。
- `crashes-since-final-install.txt`、`after-viewer-window.txt`、`final-viewer-window.txt`：稳定性和窗口证据。
- `before/`、`before-final-tags/`、`before-split-layout/`、`before-lint-cleanup/`、`before-doc-closeout/`：分阶段可恢复快照。
