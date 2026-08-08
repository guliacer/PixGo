# PixGo E2E 自动化测试

> 本目录承载**真机半自动回归脚本**，对应 [RELEASE_REGRESSION.md](../docs/RELEASE_REGRESSION.md) 中的 R3 / R7 / R8 等可通过 `adb` 客户化采证的项。
> 仍需**人工目视**判断的项（缩略图方向、UX 错误文案、延迟感知）保留在 RELEASE_REGRESSION 的清单中，不在此自动化。

## 目录约定（与 CLAUDE.md §5 测试金字塔一致）

```
tests/
├── README.md             # 本文件
└── scripts/              # bash + adb 的可执行回归脚本
    ├── lib.sh            # 公共函数（adb 封装 / fd 计数 / 包名）
    ├── install.sh        # 安装待测 APK
    ├── r3-fd-stable.sh   # R3 UsbMtpClient fd 泄漏回归
    ├── r7-browse-error.sh# R7 浏览失败 UI 反馈
    ├── r8-version-fact.sh# R8 版本事实链检查
    └── run-all.sh        # 串联全部回归项并产出报告
```

> 人工目视清单只有一份真相：[RELEASE_REGRESSION.md](../docs/RELEASE_REGRESSION.md)。本目录不再维护机器可读副本，避免两处清单各飘各的。

## 使用方式

```bash
# 1. 插上设备，开启 USB 调试
adb devices   # 应至少一个 device 项

# 2. 安装待测 APK
./tests/scripts/install.sh app/build/outputs/apk/debug/app-debug.apk

# 3. 跑回归脚本
./tests/scripts/run-all.sh [--report-out path]
```

## 与单元测试的边界

- `app/src/test/` 仍为纯单元测试；本目录只做真机端到端。
- 脚本**不模拟设备连接**——脚本只在你已插入相机/FTP 服务器的前提下采集证据。
- 若 `adb` 不可用或无设备，脚本退出码 2 并提示。

## 依赖

| 工具 | 用途 | 环境检测 |
|------|------|---------|
| `adb` | 设备交互 | `which adb` |
| `curl` | FTP 探活 | `which curl` |
| `grep`/`awk` | 日志解析 | 内置 |

## 报告

`run-all.sh` 产出一份 Markdown 报告到 `tests/out/report-<ts>.md`，含每项 ✅ / ❌ 与日志摘录，可直接贴回 RELEASE_REGRESSION 的「抽检设备历史」表。
