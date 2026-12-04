# 手机相册输入修复验收

日期：2026-12-04；基线：1.0.1 / versionCode 2 / Room 14。未新增依赖、Manifest 权限或测试套件。

## 实现
- 原图、更换原图、参考图新增/替换直接使用系统照片选择器；保留素材库入口和查询。
- 参考图按剩余名额多选，最多五张；取消保留原选择，重复选择有反馈。
- IO 线程复制到持久目录并沿用素材登记；校验实际图像内容，清理临时文件；JPEG/PNG/WebP 保留原字节，其他 Android 可解码输入转为 JPEG。
- 三语加载、读取失败、超限、格式错误与重复提示已接入。

## 验证命令
powershell -NoProfile -File .\scripts\build.ps1 -Mode Debug

最终构建与设备 APK 一致性见同目录 CONNECTION_HELP_LAYOUT_VALIDATION.md。

## 实际通过：MuMu Android 15
- 仅有部分媒体访问时，点“选择原图”直接打开系统相册，能选择用户指定目录中的照片并返回预览，没有要求完整相册权限。
- 原图一张、参考图多选两张均显示真实照片。
- 已有两张参考图时，系统最多选择剩余三张；尝试第四张被系统限制，总数保持五张。
- 更换参考图进入单选并替换对应位置；取消原图选择保留原图。
- 由素材库查询并复用先前导入的参考图，未新增文件副本。
- 六张 WebP 导入副本逐一对比 SHA-256，与源文件一致。
- BMP 转 JPEG 后可正常预览；未单独使用 HEIF/AVIF 样本验收。
- 完成后没有 .part 临时文件。
- 后台返回和实际终止/重建进程后，原图与五张参考图选择、文件和预览均恢复。首次 am kill 未终止进程的尝试单独留档，没有将该尝试当作进程死亡验收。

## 边界
- 真机 RMX3706 在本轮实现期间从 ADB 断开，最新相册修复版本尚未安装和真机验收；此前已安装的权限修复版本不计为本项通过。
- 当前生图模型未证明 REFERENCE_GENERATE 能力，其参考图入口按既有能力门禁隐藏；该分支已接线但未作运行验收。
- 本轮未发起模型分析/生图请求，不将预览成功等同为远端模型调用通过。
- 无真实相机；本轮图像由用户指定的本地目录提供，并经系统相册入口选入。

## 修改文件
- app/src/main/java/com/pixgo/app/core/asset/AssetLibraryRepository.kt
- app/src/main/java/com/pixgo/app/viewmodel/AiRetouchViewModel.kt
- app/src/main/java/com/pixgo/app/ui/screens/AiRetouchScreen.kt
- app/src/main/java/com/pixgo/app/ui/screens/AiGenerationWorkspace.kt
- app/src/main/java/com/pixgo/app/ui/components/AiError.kt
- app/src/main/java/com/pixgo/app/ui/test/PixGoTestTags.kt
- app/src/main/res/values/phone_photo_input.xml
- app/src/main/res/values-en/phone_photo_input.xml
- app/src/main/res/values-ja/phone_photo_input.xml
- .Codex/plans/pixgo-phone-photo-input.md
- docs/decisions/ADR-0011-system-photo-picker-input.md
- CHANGELOG.md

## 仓库外证据
C:\Users\Admin\.frago\data\pixgo\20261204-permission-audit\phone-photo-input：样本清单、导入文件校验和、mumu-results.json。
证据根的 21–27 号截图记录系统选择器、返回预览、多选限制、替换与恢复。
