# PixGo 1.0.1 基线整理

## 授权与范围
2026-12-02 用户明确要求删除非项目需要的文件、删除测试文件、优化并锁定当前版本，为新功能开发做准备。本方案属于该指令的执行记录。

## 问题与影响
- 现存 8 个 JVM 测试文件、tests/ 脚本与无效测试依赖相互脱节。
- 根目录混有设备日志、数据库副本、UI 转储和损坏的旧 APK。
- JAVA_HOME 已失效，但 Android Studio 内置 JDK 17 可用。
- 规则中的 AGP/Gradle 版本、测试说明和发布检查入口与实际工程不一致。

## 实施
1. 在仓库外保存源代码、Git 历史和本机调试文件快照。
2. 移除测试源码、测试脚本、测试专用依赖、过时计划和可再生的旧构建缓存。
3. 保留产品源码、图标和截图、Room 迁移及 schema、Gradle wrapper、本机 SDK 与签名配置。
4. 增加具备 JDK 自动回退的 Windows 构建验证入口，整理规则、开发说明和发布门禁。
5. 固定 versionName=1.0.1、versionCode=2、Room schema=10；验证后保留在 codex/prepare-feature-baseline，并按用户后续要求创建本地回滚 commit；不创建新 tag、不推送、不发布。

## 完成标准
- app/src/test 与 tests/ 已移除，构建不再引用测试专用依赖。
- assembleDebug、lintDebug、assembleRelease 均实际执行；release 保持 minify 和 shrinkResources。
- 版本锁、发布包体积和 Git diff 检查通过；真机验证范围如实记录。
- 跟踪文件删除项可从仓库外 Git bundle/source ZIP 恢复；本机调试文件有独立副本；可再生构建缓存不做备份。整理后的改动保持可审阅。