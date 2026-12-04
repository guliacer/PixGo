# 素材与作品网格密度滑杆验收（2026-12-04）

## 最终要求与实现
用户要求用参考图的紧凑滑杆浮层代替四个大菜单按钮，明确项目最多六列、网格入口隐藏列数数字，并校正滑杆中点应为 4。最终可选择每排 2、3、4、5、6 张照片，不是 10 列。

- 工具栏只保留网格图标和下拉箭头，不显示当前列数；旁边的素材/作品总数保留。
- 点击入口打开 224dp 宽的小浮层；固定标注 2 列 / 4 列 / 6 列。中点是量程刻度而非当前值，选择 2 或 6 时中间仍为 4。取消中间当前值高亮胶囊，避免误导。
- 当前选择由圆形滑块和选中刻度表示。点击轨道或拖动直接更新网格，不需要确认按钮；点外部或系统返回关闭。没有大型逐项按钮或底部面板。
- Slider 范围为 2f..6f、steps=3；UI 回调、ViewModel 更新与 SavedStateHandle 恢复均限制在 2–6。GridCells.Fixed 按实际选择排列。可访问语义继续报告真实当前列数。
- 两列保留名称和参数，三列保留单行名称，四至六列照片优先；RAW/视频标记不遮挡收藏。大图查看功能保留。
- 列数及模式使用 ViewModel / SavedStateHandle，保留列表往返、照片返回及窗口变化的选择。未新增长期偏好存储，不承诺跨新任务冷启动的偏好保存。

## 修改文件
- W:/PixGo/app/src/main/java/com/pixgo/app/ui/screens/AssetLibraryScreen.kt
- W:/PixGo/app/src/main/java/com/pixgo/app/viewmodel/AssetLibraryViewModel.kt
- W:/PixGo/app/src/main/java/com/pixgo/app/ui/test/PixGoTestTags.kt
- W:/PixGo/app/src/main/res/values/asset_grid.xml
- W:/PixGo/app/src/main/res/values-en/asset_grid.xml
- W:/PixGo/app/src/main/res/values-ja/asset_grid.xml
- W:/PixGo/.Codex/plans/pixgo-asset-grid-columns.md
- W:/PixGo/CHANGELOG.md
- W:/PixGo/docs/integrations/ASSET_GRID_COLUMNS_VALIDATION.md

本次隐藏入口数字及中点纠正仅修改 AssetLibraryScreen.kt 及方案、日志、验收文档；其余文件属于本功能此前已实施的改动，没有重写无关模块。

## 最终构建、lint 与安装
```powershell
powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Debug
C:/Android/adb.exe -s 127.0.0.1:16384 install -r -t W:/PixGo/app/build/outputs/apk/debug/app-debug.apk
```

- 固定中点版 Debug 构建及 lint 成功（2m32s，exit 0）：assembleDebug + lintDebug。
- lint：0 errors / 106 warnings / 14 informational；修改的网格 Kotlin、集中标识与资源无 lint 问题。没有将既有警告写成零警告。
- 版本锁保持 1.0.1 / code 2 / Room 14；本功能未改依赖、权限或 schema。
- 仅在 MuMu 升级安装，最终安装 base.apk 与本地 APK 的 SHA-256 一致，见 final-installed-package.json。
- 中/英/日四个资源键及格式参数核对一致；没有分别切换英文/日文运行时界面。
- 未执行 Release 或发布。未恢复测试目录/依赖，未将空 Gradle test 当作业务验收。

## 最终 MuMu 交互验收
固定设备 127.0.0.1:16384，使用已有真实照片及作品；读取 UI XML 的实际卡片边界、标签及照片 ID，并保存截图。素材与作品总数以当前数据为准，不写死为通过条件。

| 场景 | 结果 |
| --- | --- |
| 入口不显示数字 | 素材与作品入口的可见文本均为空，视觉仅网格图标和箭头；外侧总数仍显示 |
| 固定中点 4 | 2、3、4、5、6 档及连续拖动时标签均为 2 列 / 4 列 / 6 列 |
| 五档实际照片数 | 完整可见行分别为 2、3、4、5、6 张；没有 10 列选项 |
| 紧凑浮层 | 默认字体约 224×86dp；细滑轨、圆形滑块和五个刻度，没有大按钮 |
| 真正拖动 | 5→2、2→6 拖动成功，照片排列和滑块/刻度同步，中点始终为 4 |
| 列表返回网格 | 6 列→列表→点击网格入口；不拖动也恢复 6 列，关闭浮层后仍保持 |
| 照片查看返回 | 从 6 列打开照片，关闭查看器后仍为 6 列且首行照片 ID 保持 |
| 素材与作品 | 作品首行为 6 张、末行为剩余 4 张；返回素材仍保留 6 列 |
| 窄屏大字体 | 1080×2400 / 480dpi（360dp）、font_scale=1.5，3 列、固定标签和无数字入口通过；浮层约 93.7dp 高 |
| 宽屏 | 2560×1600 / 320dpi（1280dp），6 列、固定标签和无数字入口通过 |
| 显示恢复 | 已恢复 1320×2868 / 480dpi / font_scale=1.0；恢复后 6 列仍保留，最终回到截图原有的 2 列并打开固定刻度浮层 |

## 修复前记录与未验证边界
- 初版滑杆从列表切回时，同一列数不触发 Slider.onValueChange，已改为点击入口即切回网格；最终 46-fixed-list-back-six 为修复后通过证据。
- 旧版浮层取证及入口定位的中断记录保留，不计为最终通过。最终只使用 40–60 前缀、两个 final-fixed 回归 JSON 与 fixed-midpoint 构建日志验收；不以四按钮或动态中点版本的成功代替本次结果。
- 未操作真实手机，未重复 USB 相机、FTP、AI 模型、Gallery 链路、物理折叠铰链或系统进程回收验证。MuMu 不透明 caption 标题栏属于既有模拟器窗口边界，本次未修改。

## 性能与安全影响
沿用现有 LazyVerticalGrid、缩略图缓存和并发限制；未新增原图解码、全图库位图常驻、后台任务或网络请求。密集网格可见照片增多，未做独立性能压测。保存状态仅查看模式与列数，无新增敏感数据。

## 仓库外证据
C:/Users/Admin/.frago/data/pixgo/20261204-asset-grid-slider

- before/、before-hide-toolbar-count/、before-fixed-midpoint/、before-final-validation/：阶段修改前快照。
- debug-fixed-midpoint-build.log：最终构建及 lint 完整日志。
- final-installed-package.json：最终安装包一致性。
- final-fixed-default-regressions.json：五档、拖动、列表/照片返回与素材/作品结果。
- final-fixed-responsive-regressions.json：宽窄屏、大字体、显示恢复及最终状态。
- 40–60 前缀的截图、XML、行数和浮层结果 JSON：最终版本逐项证据。
- fixed-midpoint-preview.png：当前为 2 列时，中点仍为 4 列、入口无列数数字的最终局部截图。

旧四按钮实现证据位于 C:/Users/Admin/.frago/data/pixgo/20261204-asset-grid-columns，仅作历史追溯。
