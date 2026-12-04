# 摄影风格效果预览

日期：2026-12-03。本地实现，尚未发布。

## 实现与内容性质

- 十类摄影题材、每类六种风格，共60张独立1024×1024 WebP，内置于drawable-nodpi；每个AiPhotoStyle显式绑定对应资源。
- 预览由已配置Agnes图像模型生成，明确标记为风格示意，不是用户原片的真实修图结果，也不保证单次修图复现示意图。
- 默认440dp手机内容宽度使用三列方形图片卡片；窄屏/大字体两列、较宽面板四列。点卡片查看完整图与修图方向，明确应用后才更新风格；关闭保留原选择。
- 完整预览使用Fit，不裁切原始示意图；手机上下布局，横屏左右分栏，内容可滚动、操作保持可达。工作台显示当前风格缩略图。
- 浏览与选择不调用AI、不运行时下载、不覆盖原图，也不把示意图自动加入分析参考图。三语使用现有语言和Material3体系。

清单 `ai-style-previews.json` 含每张图的模型、提示词、源图/资源哈希和尺寸，不含凭据。生成源图与过程在仓库外 `C:\Users\Admin\.frago\data\pixgo\20261203-style-previews`。

## 最终构建与静态检查

以本次紧凑布局的最终包为准，替代较早accepted/delivery构建记录：

- `powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug`通过，assembleDebug与lintDebug完成，2分22秒。
- `powershell -NoProfile -File .\scripts\build.ps1 -Mode Release`通过，lintRelease、签名与APK门禁完成，2分21秒；release为13,420,618字节，约12.80MiB。
- lint错误均为0；Debug105条、Release100条警告仍保留，未宣称零警告。
- 60个模板、60张可解码且哈希独立的图片一一对应；60张资源的原始字节哈希均在最终release APK中找到。
- 中英日各202个唯一资源键一致；版本1.0.1/code2、Room14、依赖目录和权限与本轮保护快照一致。
- 未恢复项目测试源码或测试依赖，未把Gradle的测试lint模型生成任务计为自动测试通过。

最终证据根：`C:\Users\Admin\.frago\data\pixgo\20261203-iphone-layout`，包括debug-final.log、release-final.log、final-static-validation.json与实际设备截图。

## 设备验证

仅MuMu127.0.0.1:16384：

- 默认440dp竖屏下三列、两排六种风格完整可见；写真、婚礼、产品与宠物分类切换、大图打开、关闭保留选择、明确应用、再次打开显示保留操作均已检查。
- 320dp/130%字体/深色回退两列，最后的宠物运动分类仍可见；大图描述可读，关闭和应用按钮均在屏内。
- 横屏2868×1320预览为左右分栏，完整图片和两个操作均可达；风格面板可滚动。
- 本轮显示比例与首页/工作台布局的详细记录见 `PHONE_LAYOUT_VALIDATION.md`。

飞行模式专项：此前MuMu飞行模式关闭了ADB网络桥，已通过模拟器管理接口恢复。没有将中断的离线冷启动算作通过；无网络资源依赖由代码与APK检查确认。本轮没有再次切换飞行模式，没有操作真机。
