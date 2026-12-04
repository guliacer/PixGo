# 重构前版本快照（2026-12-04）

## 回滚坐标

- 仓库：guliacer/PixGo。
- 快照分支：codex/prepare-feature-baseline。
- 固定标签：checkpoint/pre-refactor-20261204；创建后保留原指向，不用于移动发布版本。
- 应用：com.pixgo.app，versionName 1.0.1，versionCode 2。
- 数据库：Room 14；以当前 PixGoDatabase.VERSION、app/schemas/ 与 version-lock.json 为准。
- 此快照保存当前工作区的素材中心、AI 修图/生图、作品版本、Gallery 接口、权限及界面改动。未修改本次请求开始时的生产源码、依赖、权限或 schema，也没有发布新 APK/GitHub Release。

## 本次真实验证

| 检查 | 命令或证据 | 结果 |
| --- | --- | --- |
| 版本锁 | powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Lock | 通过：1.0.1 / code 2 / Room 14 |
| 基线构建 | powershell -NoProfile -File W:/PixGo/scripts/build.ps1 -Mode Baseline | 通过：assembleDebug、lintDebug、assembleRelease；Gradle 7 分 49 秒 |
| Debug lint | app/build/reports/lint-results-debug.xml | 0 错误、177 警告；不声明零警告 |
| Release APK | 脚本签名、非 debuggable、包名/版本、体积门禁 | 通过；13,574,818 字节，约 12.95 MiB |
| Release SHA-256 | pixgo-1.0.1.apk | 64edf8a673683fbde353c85ccc21e05e8b04045cad77de6feae8da003652bdd7 |
| 源码稳定性 | 对比本次开始时 220 个待保存文件的 SHA-256 | 构建期间无变化 |
| Git 差异 | git diff --cached --check | 本次已暂存源码检查通过；追加本文后提交前再次检查 |

构建由 frago recipe execution exec_bee0f71e0790 记录，开始于北京时间 2026-12-04 20:30:13，结束于 20:38:09。完整结果可用 frago recipe execution exec_bee0f71e0790 查阅。仓库外证据、工作区副本、Git bundle 与签名 APK 保存在 C:/Users/Admin/.frago/data/pixgo/20261204-pre-refactor-checkpoint/。

未重新执行真机/模拟器界面、真实相机 USB、FTP 发送端、AI 供应商、Gallery、数据库迁移或覆盖安装验证。未恢复测试目录或测试依赖，也未将 lint 的测试模型生成任务计为自动测试通过。历史文档中各自记录的验收不代表本轮重新执行。

## 保存范围

将本次已有的 220 个源码、资源、schema、方案和文档文件连同本快照说明保存到 Git。60 张内置摄影风格 WebP 是产品资源，包含在快照中。

keystore.properties、local.properties、签名密钥、APK、构建缓存和设备/运行日志保持仓库外，不提交。本机配置与用户设备上的数据库、照片、凭据不属于 Git 源码快照，不能以检出源码替代设备数据恢复。

## 使用回滚点

工作区干净且没有待保留的后续改动时，可以从标签新建恢复分支：

~~~powershell
git switch -c codex/restore-pre-refactor checkpoint/pre-refactor-20261204
~~~

也可以在独立目录检出该标签以比较旧实现。后续重构使用独立分支 codex/project-refactor；保留现有 v1.0.0、v1.0.1 与此 checkpoint 标签，不执行强制推送或覆盖已有历史。源码回滚不自动回退手机数据。

## 文档解释

2026-12-02 的 docs/BASELINE.md、PROJECT_DEVELOPMENT_PLAN.md 和部分治理说明属于较早 Room 10 整理基线。本次已核对的当前实现为 Room 14，不以改写历史记录掩盖演进；后续重构阶段再分别整理现行文档与历史记录。
