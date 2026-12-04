# 权限核验与重复请求修复验收

日期：2026-12-04；基线：1.0.1 / versionCode 2 / Room 14。未新增依赖、Manifest 权限或测试套件。

## 实现
权限状态取实时系统结果，区分完整、部分、缺失、USB 待连接；运行时只请求缺失项。移除首页无条件 USB 说明弹窗，合并按设备请求防重。权限页在恢复、窗口重获焦点、USB 插拔时更新。

## 构建
命令：powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug。
首版权限修复、IO 核验补丁、窗口焦点刷新、相册与页面集成版本均执行实际 Debug 构建及 lint；最终产物见 CONNECTION_HELP_LAYOUT_VALIDATION.md。
没有执行或恢复已经移除的自动测试套件。Gradle 的 lint model 任务不作为测试结果。

## 真机 RMX3706（Android 16）已验证的版本边界
以下结果对应相册改动和窗口焦点补丁之前的第二版权限修复 APK：
- 覆盖安装成功，保留数据与首次安装时间 2026-08-04 14:58:01。
- 媒体、通知原授权仍在；没有撤销真机权限。
- 权限页显示已授权、USB 待连接，完成直接返回，无重复系统弹窗。
- 无相机时连续点击 USB 六次，没有应用说明或系统授权弹窗；冷启动直接首页。
- 当时设备包与本地包校验和一致。
本轮最终 APK 因真机掉线尚未覆盖安装，不把上述结果当作最新页面与相册真机验收。

## MuMu Android 15 已验证
- 全权限冷启动首页；已允许时主按钮完成，USB 待连接。
- 仅通知缺失时，只请求通知，没有再请求媒体。
- 实际选择有限照片后，images/video=false、selected=true，可继续使用，冷启动不反复引导。
- 部分访问下仍可用系统照片选择器导入新的原图和多张参考图。
- 系统应用设置前台时将通知从拒绝改为允许，返回后自动显示已授权和完成，无需点击主按钮再触发刷新。
- 测试结束恢复照片、视频、部分访问、通知的原全量授权，以及原屏幕与字体参数。

## 未验证
- 用户点击拒绝通知后不重复提示的完整分支未验证；中途原尝试已被确认返回，未作为通过。
- 没有实体相机；USB 已有授权、缺失时系统弹窗、自动/手动同时触发及拔插释放尚无真实设备验收。

## 修改文件
- core/permission/PermissionManager.kt
- core/connection/ConnectionManager.kt
- core/connection/ConnectionTroubleshooter.kt
- core/connection/usb/UsbConnectionDiagnostics.kt
- core/connection/usb/UsbMtpClient.kt
- viewmodel/HomeViewModel.kt
- viewmodel/ConnectionTroubleshootViewModel.kt
- ui/screens/PermissionScreen.kt
- ui/screens/HomeScreen.kt
- ui/screens/HomeHeaderBar.kt
以上源码均位于 app/src/main/java/com/pixgo/app/。
- app/src/main/res/values/permission_audit.xml 及 values-en、values-ja 对应资源
- .Codex/plans/pixgo-permission-audit.md
- docs/decisions/ADR-0010-permission-state-and-request-deduplication.md
- CHANGELOG.md

## 仓库外证据
C:\Users\Admin\.frago\data\pixgo\20261204-permission-audit：构建日志、MuMu 结果、partial-media-package.txt、设置返回截图与结果。
physical-device 子目录保留原真机安装、权限、截图与 APK 一致性证据。
