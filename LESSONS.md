# LESSONS

> 跨会话错题本。每条来自真实事故或提交，不写泛泛而谈的「最佳实践」。
>
> **怎么用**：改代码前先看下面的索引，按领域只读 0–2 条相关条目；不要整篇通读（审计除外）。
> **怎么来**：循环 Agent 只能把候选写到 `~/bot/out/lessons-proposal.md`，人工夜审确认后合入。
> **怎么退**：
> - 同一教训在 **3 个不同日期**出现 → 晋升到 `docs/code-standards.md`，索引标记 `已晋升`。
> - 过时、冲突或被硬规范完全覆盖 → 合并或退役，索引标记 `已退役`；正文保留一行指向。
> - 超过 200 行或 25 条 → janitor 在夜间报告里提议拆分/合并，人工决定。
> - janitor 对已有条目去重、累加出现次数与日期，不重复造新条目。

## 索引

| ID | 领域 | 一句话规则 | 出现 | 证据 | 状态 |
| --- | --- | --- | --- | --- | --- |
| L01 | 引擎/删除 | 删 jail 前必须先 `umount`，只走 `RootExec.deleteJail()` | 1 次（历史） | ARCHITECTURE §4.1 | 生效 |
| L02 | 引擎/兼容 | `targetSdk` 保持 28，升级前先证明 PRoot/二进制可执行 | 1 次（历史） | ARCHITECTURE §3 | 生效 |
| L03 | 构建 | Gradle 命令必须带 `-Pandroid.newDsl=false` | 1 次（历史） | `ci.yml` | 已退役 |
| L04 | 构建/环境 | WSL 构建走 `~/bot/bin/wsl-gradle.sh` | 1 次（历史） | `wsl-gradle.sh` | 生效 |
| L05 | 构建/Flutter | `flutter/` 验证在 Windows 侧跑 | 1 次（历史） | `win-flutter.sh` | 已退役 |
| L06 | 提交 | 禁止 `git add -A` / `git add .` | 1 次（历史） | `.gitignore` | 生效 |
| L07 | CI/流程 | CI 红灯不许合并、不许发版 | 1 次（历史） | `ci.yml` / `release.yml` | 生效 |
| L08 | 发布 | 不手改版本号 / tag / Release | 1 次（历史） | AGENTS §3 | 生效 |
| L09 | 验证/流程 | 真机项不得宣称「已修复」 | 1 次（历史） | ARCHITECTURE §8 | 生效 |
| L10 | 引擎/升级 | 改容器路径必须测旧→新升级与硬链接工具 | 1 次（2026-12-08） | `4d15061` | 生效 |
| L11 | bridge/安全 | bridge 启动失败不得覆盖已有 admin-token | 1 次（2026-12-06） | `53e27ee` | 生效 |
| L12 | 推送/并发 | 推送必须走 `push.sh`（加锁 + rebase） | 1 次（历史） | `push.sh` | 生效 |
| L13 | 运行环境/飞书 | 飞书长连接偶发重连，不要因一次断连重启 listener | 1 次（历史） | `listen.log` | 生效 |
| L14 | 流程/范围 | 新功能 / UI / 产品取舍留人工 | 1 次（历史） | LOOP §1 | 生效 |
| L15 | 验证/环境 | MuMu x86_64 不能替代 arm64 / root 真机验证 | 1 次（历史） | AGENTS §0、§9 | 生效 |

## L01 删除 jail 前必须先卸载 bind mount

- **领域**：引擎/删除 · **出现**：1 次（历史） · **状态**：生效
- **事故**：chroot 包装脚本把宿主 `/dev`、`/data` 等 bind 进 jail，进程退出后挂载仍然存在；
  此时直接 `rm -rf` 会穿过挂载点删掉宿主目录。真机上已经造成过一次数据清空。
- **规则**：所有删除 jail 的路径必须走 `RootExec.deleteJail()`：白名单校验 → 从
  `/proc/mounts` 收集 jail 下挂载并 `umount -l` → `rm -rf` → 断言目录已消失。
  禁止直接 `rm -rf <jail>`。
- **证据**：`AGENTS.md` §5；`docs/ARCHITECTURE.md` §4.1。

## L02 targetSdk 必须保持 28

- **领域**：引擎/兼容 · **出现**：1 次（历史） · **状态**：生效
- **原因**：Android 10+ 对 `targetSdk >= 29` 禁止 exec 应用数据目录里的文件（W^X / SELinux）。
  PRoot 和容器内 CLI 都依赖这个能力。
- **规则**：不要随手升 `targetSdk`。确需升级时，先证明 PRoot、容器内二进制、CLI 仍能执行，
  并在真机上验证无 root / 有 root 两条路径。
- **证据**：`AGENTS.md` §5；`docs/ARCHITECTURE.md` §3。

## L03 Gradle 必须带 `-Pandroid.newDsl=false`

- **状态**：已退役（2026-12-15 移除 Flutter 模块后不再需要该开关）。

- **领域**：构建 · **出现**：1 次（历史） · **状态**：生效
- **原因**：Flutter 插件解析 AGP 的 legacy `BaseExtension`，AGP 9 的新 DSL 不再注册它；
  这个参数只能从命令行传，`settings.gradle.kts` 里设不了。
- **规则**：所有 `testDebugUnitTest` / `assembleDebug` / `assembleRelease` 命令都带
  `-Pandroid.newDsl=false`。漏掉会触发 Flutter 插件 NPE。
- **证据**：`.github/workflows/ci.yml`。

## L04 WSL 构建走 Windows 工具链

- **领域**：构建/环境 · **出现**：1 次（历史） · **状态**：生效
- **原因**：WSL 侧只有 Java 25，Android SDK / Flutter 在 Windows 的 `C:\dev-toolchain`；
  `local.properties` 也是 Windows 路径。直接 `./gradlew` 可能拿到错误 JDK 或找不到 SDK。
- **规则**：项目根目录验证统一用 `~/bot/bin/wsl-gradle.sh`（内部 `wslpath` + `gradlew.bat`）。
  这个脚本缺失或 `cmd.exe` 不可用时，停下来报告，不要改成直接 `./gradlew` 硬跑。
- **证据**：`~/bot/TICK.md`；脚本本体 `~/bot/bin/wsl-gradle.sh`。

## L05 Flutter 验证在 Windows 侧做

- **状态**：已退役（2026-12-15 Flutter 前端已删除，界面统一为 Jetpack Compose）。

- **领域**：构建/Flutter · **出现**：1 次（历史） · **状态**：生效
- **原因**：WSL 没有 Flutter；`flutter/` 是应用唯一前端，Gradle 构建也依赖它。
- **规则**：动了 `flutter/` 时用 `FLUTTER_PROJECT=<repo>/flutter ~/bot/win-flutter.sh analyze`
  和 `... test`。只有环境不可用（找不到 Flutter / UNC 报错）才跳过，并在汇报里注明
  「flutter analyze/test 未跑（环境不可用），以 CI 构建为准」。
- **证据**：`AGENTS.md` §2；`~/bot/win-flutter.sh`。

## L06 禁止 `git add -A` / `git add .`

- **领域**：提交 · **出现**：1 次（历史） · **状态**：生效
- **事故**：仓库根会落飞书附件 `attachments/`、构建产物、循环日志；`git add -A` 会把它们扫进提交。
- **规则**：先 `git add -u`，新增文件逐个显式 `git add <path>`；提交前 `git status` 确认
  没有 `attachments/`、APK、`jniLibs/`、`release-notes.md`、循环 state/日志。
- **证据**：`~/bot/TICK.md`；`.gitignore`。

## L07 CI 红灯不许合并 / 不许发版

- **领域**：CI/流程 · **出现**：1 次（历史） · **状态**：生效
- **规则**：PR 必须 `ci.yml` 通过才合并；`main` 的 `release.yml` 失败时先修或回滚，
  不要继续叠加提交。循环 Agent 只推 `loop/*` 分支开 PR，不直接推 `main`。
- **证据**：`.github/workflows/ci.yml`、`release.yml`。

## L08 不要手改版本号 / tag / Release

- **领域**：发布 · **出现**：1 次（历史） · **状态**：生效
- **原因**：`release.yml` 在每次 push `main` 时自动生成 `versionName = 0.1.<run_number>`、
  `versionCode = 1000 + run_number`，并创建/更新 GitHub Release。
- **规则**：不要手动升版本、打 tag、发 Release；本地 `versionName` 由
  `localVersionName()` 推导（无 tag 时 `0.1.0-dev`），只是本地基线。
- **证据**：`AGENTS.md` §3。

## L09 真机项 CI 覆盖不了，不得宣称「已修复」

- **领域**：验证/流程 · **出现**：1 次（历史） · **状态**：生效
- **范围**：PRoot 启动、chroot、DNS、root 权限、Magisk、安装升级、设备文件操作。
- **规则**：循环只能报告「构建与单测通过 / MuMu 冒烟通过」；真机项必须标注
  「待人工真机验证」。不要用 CI 绿灯或 MuMu 绿灯推断 arm64/root 真机行为。
- **证据**：`AGENTS.md` §9；`docs/ARCHITECTURE.md` §8。

## L10 容器改名后硬链接工具会失效

- **领域**：引擎/升级 · **出现**：1 次（2026-12-08） · **状态**：生效
- **事故**：容器目录改名后，`unzip` 等依赖硬链接的工具失效，CLI 无法更新。
- **规则**：改容器路径 / 安装目录 / 升级逻辑时，必须测试「旧容器 → 新容器」的升级路径，
  包括 `unzip`、硬链接、CLI 自更新。
- **证据**：commit `4d15061`（Android：修复容器改名后 unzip 等硬链接工具失效导致无法更新 CLI）。

## L11 bridge 启动失败时不要覆盖 admin-token

- **领域**：bridge/安全 · **出现**：1 次（2026-12-06） · **状态**：生效
- **事故**：bridge 启动失败会覆盖已有的 `admin-token`，导致手机端配对失效。
- **规则**：token 只在不存在时生成；启动失败路径不得改写已有 token；相关改动补
  `bridge/test/auth.test.ts` / `pairing.test.ts`。
- **证据**：commit `53e27ee`（Android：修复 bridge 启动失败时覆盖 admin-token）。

## L12 并发推送必须加锁 + rebase

- **领域**：推送/并发 · **出现**：1 次（历史） · **状态**：生效
- **原因**：飞书循环、repo 循环、夜间循环可能同时产生提交；直接 `git push` 会互相拒绝，
  甚至覆盖对方工作。
- **规则**：所有推送走 `~/bot/loops/bin/push.sh <branch>`（`flock` 串行 + `fetch` + `rebase`）。
  禁止 `git push --force`；被拒绝时先 rebase，冲突就停下来报告。
- **证据**：`~/bot/loops/bin/push.sh`；`docs/LOOP.md`。

## L13 飞书长连接会频繁重连

- **领域**：运行环境/飞书 · **出现**：1 次（历史） · **状态**：生效
- **现象**：`logs/listen.log` 里常见 `no close frame received or sent`，随后自动重连。
- **规则**：不要因为一次断连就重启 listener；夜审统计近 24h 重连次数，异常升高时检查
  Clash / fake-ip / `FEISHU_WS_PROXY`。`start_listener.sh` 已有崩溃自动重启。
- **证据**：`~/bot/logs/listen.log`；`~/bot/feishu_listen.py` 的 proxy 兼容代码。

## L14 新功能 / UI 改动留给人工

- **领域**：流程/范围 · **出现**：1 次（历史） · **状态**：生效
- **原因**：AI 不知道「大部分用户是否用得上」，也做不了审美判断；自动实现新功能容易范围膨胀。
- **规则**：循环只处理 bug、回归、构建失败、小修复。新功能、界面改动、产品取舍：
  回复说明并等待人工夜审，不直接开工。
- **证据**：`docs/LOOP.md` §1；yetone 维护 magpie 的公开做法。

## L15 MuMu x86_64 不能替代 arm64 / root 真机验证

- **领域**：验证/环境 · **出现**：1 次（历史） · **状态**：生效
- **原因**：MuMu 是 x86_64，能验证 Flutter UI、安装启动和大部分 JVM/Kotlin 逻辑；但
  PRoot 的 arm64 loader、chroot/Magisk、DNS、设备文件、真实升级路径与 arm64 真机不同。
- **规则**：`android-use` 冒烟只能写「MuMu 冒烟通过」；真机项标注「待真机验证」。
  不要用 MuMu 绿灯推断 arm64 / root 行为。
- **证据**：`AGENTS.md` §0、§9；`docs/ARCHITECTURE.md` §11。

## 晋升与退役记录

（暂无。晋升后在此记一行：日期 / 条目 / 去向 / 原因。）
