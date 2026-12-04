# FTP 保存位置快捷入口（2026-12-04）

## 问题与用户确认
用户明确要求点击 FTP 接收卡片中的文件夹即可快速更换保存位置。当前图标和路径仅用于展示，用户必须到设置中修改。

## 影响与边界
这是已有保存目录设置的快捷入口，不新增存储协议或权限、不修改 FTP 收件箱/最终落盘架构。复用 OpenDocumentTree、持久目录授权、SettingsViewModel.setSavePath 与 SettingsRepository，继续由现有 FileSaveHelper 和 finalizer 决定最终保存位置。保留所有无关工作区修改、版本、Room schema、依赖和用户原图。

## 动作
- 文件夹图标和整行路径作为同一个至少 48dp 高的可点击区域，增加轻量右箭头，保持卡片原有视觉。
- 直接打开系统目录选择器，已有文档目录时以该 URI 作为初始位置；确认后保留读写授权并更新全局保存目录，FTP 页面立即跟随已有状态显示实际路径。
- 未启动及正在接收两种卡片共用入口；取消不改变设置，无法打开选择器或保留授权时显示可恢复反馈。
- 集中中/英/日文案与 PixGoTestTags。不新增依赖或测试目录。

## 完成标准
- scripts/build.ps1 -Mode Debug（assembleDebug + lintDebug）通过。
- 仅 MuMu 127.0.0.1:16384 验证点击、取消、确认路径更新、页面/重启恢复、运行中更换与必要 FTP 上传最终落盘；记录实际执行范围，不替代真实相机验收。
- 快照、构建日志与设备证据保存在 C:/Users/Admin/.frago/data/pixgo/20261204-ftp-save-location；同步 CHANGELOG 与 docs/integrations/FTP_SAVE_LOCATION_VALIDATION.md。

## 状态
已完成（2026-12-04）。最终 Debug 构建和 lint 通过；MuMu 已验证图标与路径点击、取消、目录选择、冷启动保留、运行中更换及同一 FTP 连接前后上传落盘校验。窄屏大字体通过，原保存路径、服务关闭状态和显示参数均已恢复。未操作真实手机或相机，不涉及新增依赖、权限、schema 或存储层变更。
