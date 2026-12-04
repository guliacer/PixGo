# ADR-0011: 通过系统照片选择器导入 AI 输入

## 状态
已实施，设备验证进行中（2026-12-04）。需求来自用户真机上原图选择窗口无法读取手机照片的问题。

## 背景
AI 工作台仅搜索已经登记的素材。空素材库没有手机照片入口，临时 content URI 又不能直接交给依赖本地文件的排队任务。

## 决策
- 使用现有 Activity Result 的 PickVisualMedia / PickMultipleVisualMedia，原图与替换单选、参考图按剩余数量多选。由系统处理不同 Android 版本的选择器或文件选择回退。
- 不增加媒体权限，不扩大用户已经授予的部分媒体范围。用户只向应用提供明确选择的照片。
- 在 AssetLibraryRepository 的 IO 上下文复制到 filesDir/picked-photos；采用临时文件、内容哈希目录和原子重命名，沿用 Room 素材登记 API，返回可被原有预览与 AI 工作流读取的 assetId。
- JPEG/PNG/WebP 保留原字节；其他 Android 可解码图像转为最长边不超过 4096 的 JPEG。限制输入 20 MiB 和 100 MP，转换 Bitmap 及时释放；不修改用户手机源文件。
- UI 使用已有 SavedStateHandle 保存选择；照片文件和素材登记在返回页面或任务重启后保持可读，不依赖一次性的 URI 访问权。应用冷启动后可从素材库复用。
- 导入过程限制重复提交，取消选择不变更输入，失败显示可重新选择的反馈，重复参考图不计入数量。

## 后果
没有依赖、版本、schema 或 Manifest 权限变更。选择的照片产生应用内持久副本，清除缓存不会移除它；清除应用数据或卸载会移除该副本。暂不扩展整机媒体扫描或自动上传，AI 请求仍由用户操作触发。

## 备选方案
1. 要求用户先导入素材再选图：入口割裂，未采纳。
2. 扫描整机 MediaStore 并请求完整相册权限：对本次明确选图操作没有必要，未采纳。
3. 仅保存 picker URI：会使后续后台文件读取依赖临时授权，未采纳。

## 验证
见 docs/integrations/PHONE_PHOTO_INPUT_VALIDATION.md 与 CONNECTION_HELP_LAYOUT_VALIDATION.md。
