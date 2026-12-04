# 阶段 1：统一素材中心与摄影项目

## 目标
将本地成功导入的照片、RAW 与视频登记为稳定素材记录，提供项目组织、筛选、收藏、详情和原文件预览入口；不改变 USB/MTP、Sony、FTP 导入算法及现有 Gallery 上传队列。

## 影响
新增 Room 素材、文件引用、素材关系和摄影项目表；数据库从当前源码版本 11 增至 12，提供 11→12 保留数据迁移并导出 schema。扩展共同导入收尾器，仅在本地文件最终路径确定后创建素材记录。增加素材库入口与详情 UI。

## 数据约束
- 原文件只读引用，不重编码、不覆盖；预览以单独文件角色记录。
- 稳定 assetId 与文件记录分离；相同本地文件重复登记应幂等。
- projectId 可空；未指定项目时进入“未归档”。
- 数据库不保存图像二进制；路径、大小、MIME、尺寸、哈希和来源作为元数据。
- 11→12 迁移只创建新表和索引，不清理或重写既有数据。

## 实施
1. 新增项目/素材/素材文件/素材关联 Entity 与 DAO、Repository。
2. 加入 Room 12 迁移与 schema；更新数据库 DAO 注入与版本锁摘要。
3. 在 TransferImportFinalizer 的最终路径确定后幂等登记新导入素材；登记异常记为可见警告，不回滚已完成的本地导入。
4. 新增素材列表和详情入口，支持网格/列表、搜索、媒体类型/收藏筛选、项目筛选、查看元数据、收藏、归档和打开原文件。
5. 新增稳定 testTag；不恢复已移除的自动化测试套件。

## 验收
- scripts/build.ps1 -Mode Debug：assembleDebug 与 lintDebug 通过。
- scripts/build.ps1 -Mode Lock：应用/工具链/Room/schema 摘要一致。
- 确认 Room 导出的 schema 12 与 migration 11→12 一致，11→12 SQL 仅创建新表/索引。
- git diff --check 通过；应用可编译，新增导航、ViewModel、DAO 均通过 Hilt/KSP。
- 未连接 Android 设备时，明确记录旧数据库真实迁移、导入、收藏、预览和旋转恢复未做设备实测。

## 不在本阶段
模型配置、AI 分析/生成、API Key 管理、Gallery API 契约/上传策略、版本对比和作品导出；按主方案后续阶段推进。


## 实施记录（2026-12-03）

- 已实现素材、文件、项目、项目关联和素材关系实体/DAO；Room 版本现为 12，保留 11→12 只创建新表/索引迁移，生成 `app/schemas/com.pixgo.app.data.PixGoDatabase/12.json` 并更新 `version-lock.json`。
- 导入收尾器在最终本地路径确定后登记素材；登记失败不回滚已落盘文件，并通过导入结果加入警告。素材库首次进入时最多扫描保存目录 2000 个照片/RAW/视频文件。
- 已增加素材网格/列表、缩略图、搜索、类型/收藏/项目筛选、详情、收藏、项目创建/归档及照片/RAW/视频打开入口。
- 验证：`scripts/build.ps1 -Mode Lock` 通过；`scripts/build.ps1 -Mode Debug`（assembleDebug + lintDebug）通过；`git diff --check` 通过。使用 Python SQLite 将 schema 11 的表初始化后运行源码中的 14 条迁移 CREATE 语句，新增 5 张表及声明索引与 schema 12 一致，已有 imported_files 样例行保持不变。
- 未执行 Android 设备上的真实 11→12 数据库升级、导入、缩略图、收藏、导航和旋转人工验证；故设备验收仍待完成。未新增或恢复自动化测试套件。
- AI 模型中心、AI 工作台与 Gallery 真实 API/用户上传链路均不属于本阶段实现。


## 后续验证与实现补充（2026-12-03）

后续已使用 MuMu 进行素材登记、FTP 导入/恢复、版本缓存更新、预览与元数据核验；缩略图缓存包含 updatedAt 版本键，HEIF/HEIC 纳入既有图片预览类型。实际相机 USB/Sony 链路未在本轮验证。AI 首条链路增加 Room 13，接口基础层继续增加 Room 14；本文前述 Room 12 为本阶段历史基线，当前以版本锁和 schema 为准。AI 接口与独立验证边界见 docs/integrations/AI_API_CONTRACT.md。
