# FTP 保存位置快捷入口验收（2026-12-04）

## 用户要求与实现
点击 FTP 接收卡片中的文件夹即可快速更换保存位置，不必跳转设置或先打开「编辑配置」。

- 文件夹图标、路径及右侧轻量箭头属于同一个可点击区域，默认最小高度 48dp。
- 点击直接打开 Android 系统目录选择器；已有文档目录 URI 时作为初始位置。确认后保留目录读写授权，并通过现有 SettingsViewModel → SettingsRepository 更新保存设置。
- 页面沿用 savePath 状态及 syncSavePath，显示最终用户可见目录；未启动及正在接收两种卡片均可使用。
- 取消不改原设置。无法打开选择器或保留授权时不提交新路径，并显示可重试反馈；此失败分支做了源码审查，本次未强制模拟无目录提供器或授权异常。
- 没有新增存储权限、依赖、schema、FTP 重启逻辑或平行目录设置；既有 FTP inbox → finalizer 落盘流程保留。路径调整是既有全局保存设置，不移动已保存的历史文件。
- 入口文案及反馈集中于中/英/日资源，新增 FTP_SAVE_LOCATION 标识；FTP 根区域导出稳定语义资源 ID，便于实际 UI 定位。

## 修改文件
- W:/PixGo/app/src/main/java/com/pixgo/app/ui/screens/FtpConnectScreen.kt
- W:/PixGo/app/src/main/java/com/pixgo/app/ui/navigation/PixGoApp.kt
- W:/PixGo/app/src/main/java/com/pixgo/app/ui/test/PixGoTestTags.kt
- W:/PixGo/app/src/main/res/values/ftp_save_location.xml
- W:/PixGo/app/src/main/res/values-en/ftp_save_location.xml
- W:/PixGo/app/src/main/res/values-ja/ftp_save_location.xml
- W:/PixGo/.Codex/plans/pixgo-ftp-save-location-shortcut.md
- W:/PixGo/docs/integrations/FTP_SAVE_LOCATION_VALIDATION.md
- W:/PixGo/CHANGELOG.md

保留整个既有 dirty 工作区，没有 reset/clean、提交、推送、打 tag 或发布。源码改写前的快照在仓库外 before/ 与 before-resource-ids/。

## 构建、lint 与安装
```powershell
powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Debug
powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Lock
C:/Android/adb.exe -s 127.0.0.1:16384 install -r -t W:/PixGo/app/build/outputs/apk/debug/app-debug.apk
```

- 最终 Debug 构建成功（2m5s，exit 0），包含 assembleDebug 与 lintDebug；完整日志 debug-final-build.log。
- lint：0 errors / 106 warnings / 14 informational。FTP 页面、快捷入口资源、导航和集中标识没有新增 lint 发现；没有将既有警告写成全项目零警告。
- Lock 校验通过：1.0.1 / code 2 / Room 14，依赖目录、权限与数据库均未在本任务修改。
- 最终 APK 升级安装至 MuMu，设备 base.apk 与本地输出 SHA-256 一致，见 final-installed-package.json。
- 三语新资源均能解析，三组键名一致；未分别运行英文与日文界面。
- 未恢复 JVM/仪器化/E2E 测试目录或依赖，未执行无用的空测试任务。没有 Release 构建或对外分发。

## MuMu 实际验收
设备固定为 127.0.0.1:16384；所有 adb 操作显式指定模拟器，没有使用真实手机。

| 场景 | 实际结果 |
| --- | --- |
| 路径整行点击 | 直接进入系统 DocumentsUI 目录选择器，没有配置中间页 |
| 文件夹图标精确点击 | 单独点击图标坐标同样打开选择器 |
| 取消 | 保留原 Photo 配置及实际 /storage/emulated/0/Pictures/Photo |
| 选择目录 A | 确认系统授权后路径立即更新，DataStore 为对应 tree URI |
| 冷启动恢复 | force-stop 后重新进入 FTP，目录 A 保持，持久目录权限可用 |
| 正在接收时更换 | FTP 已启动时选择目录 B，仍保持运行，没有重新启动服务 |
| 同连接前后上传 | 同一控制连接先向 A 上传照片，再更换 B；NOOP 和第二次上传成功 |
| 实际落盘 | 两张照片分别出现在 A 与 B，设备文件和上传源大小及 SHA-256 一致，没有写到旧默认目录或错误目录 |
| 窄屏大字体 | 1080×2400 / 480dpi（360dp）、font_scale=1.5，长路径两行显示，入口高 64dp 且可点击；取消后服务继续运行 |
| 环境恢复 | 恢复原配置值 Photo、原先关闭的 FTP 状态和 1320×2868 / 480dpi / font_scale=1.0；最终留在 FTP 页面 |

FTP 发送端为本机 Python 标准库 ftplib，通过临时 adb control/passive 端口转发连接 MuMu 内真实 FTP 服务；前后两次使用同一控制连接。转发在完成后移除，不涉及公网服务或其他设备。验证输入使用用户提供的 C:/Users/Admin/Desktop/input/人像/写真/2026-09 中一张图片的派生 JPEG，两份 QA 文件内容不同以避开重复导入；没有修改源图。模拟器中保留两个明确命名的 PixGo-QuickSave-20261204-A/B 验证目录及样本以便追溯。

初次取证因已打开的系统选择器仍在前台、以及旧页面未导出 resource-id，没有获得目标节点；关闭选择器并补齐语义资源 ID 后在最终包重测。FTP 客户端首次凭据行提取命中错误文本导致 530，修正仓库外 helper 后从实际凭据行读取并通过；不把这些中间失败计为成功。

## 性能、安全与未验证边界
新增逻辑仅在点击及选择结果时触发，没有自动扫描、后台线程或额外网络请求。采用系统目录授权，无新增权限；日志不打印密码，最终设备截图/XML 的密码区域已脱敏。改变目录不触碰既有照片。

未连接物理相机，未操作真实手机；不以本次 MuMu FTP 验收代替真实相机、USB、SD 卡/第三方云文档提供器验证。本次没有对在途单文件传输中途切目录、磁盘满或权限撤销做故障注入，未做性能压测。

## 仓库外证据
C:/Users/Admin/.frago/data/pixgo/20261204-ftp-save-location

- before/、before-resource-ids/、before-final-docs/：修改前快照。
- debug-final-build.log、final-installed-package.json：最终构建、lint 与安装包一致性。
- folder-interaction-results.json：取消、确认、冷启动与服务启动结果。
- ftp-upload-results.json：运行中更换、同连接存活、两个最终文件的真实校验。
- responsive-results.json：窄屏大字体、运行中取消与恢复显示。
- original-state.json、final-state.json：原始和最终设置/服务/显示一致性。
- 02–15 场景截图、XML、路径 JSON：实际点击与路径变化。中间旧截图仅用于追溯。
- 15-final-ready-folder-row.png：最终文件夹快捷入口局部截图。
