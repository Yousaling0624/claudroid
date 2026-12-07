# LESSONS

> 维护循环的失败经验库。改代码前先读；每条都来自真实事故或提交，不写泛泛而谈的「最佳实践」。
>
> 循环 Agent 只能把候选规则写到 `~/bot/out/lessons-proposal.md`，由人工夜审确认后再追加到本文件。
> 不要让清理循环自己改规则，否则一次误判会污染后面所有会话。

## L01 删除 jail 前必须先卸载 bind mount

- **事故**：chroot 包装脚本把宿主 `/dev`、`/data` 等 bind 进 jail，进程退出后挂载仍然存在；
  此时直接 `rm -rf` 会穿过挂载点删掉宿主目录。真机上已经造成过一次数据清空。
- **规则**：所有删除 jail 的路径必须走 `RootExec.deleteJail()`：白名单校验 → 从
  `/proc/mounts` 收集 jail 下挂载并 `umount -l` → `rm -rf` → 断言目录已消失。
  禁止直接 `rm -rf <jail>`。
- **证据**：`AGENTS.md` §5；`docs/ARCHITECTURE.md` §4.1。

## L02 targetSdk 必须保持 28

- **原因**：Android 10+ 对 `targetSdk >= 29` 禁止 exec 应用数据目录里的文件（W^X / SELinux）。
  PRoot 和容器内 CLI 都依赖这个能力。
- **规则**：不要随手升 `targetSdk`。确需升级时，先证明 PRoot、容器内二进制、CLI 仍能执行，
  并在真机上验证无 root / 有 root 两条路径。
- **证据**：`AGENTS.md` §5；`docs/ARCHITECTURE.md` §3。

## L03 Gradle 必须带 `-Pandroid.newDsl=false`

- **原因**：Flutter 插件解析 AGP 的 legacy `BaseExtension`，AGP 9 的新 DSL 不再注册它；
  这个参数只能从命令行传，`settings.gradle.kts` 里设不了。
- **规则**：所有 `testDebugUnitTest` / `assembleDebug` / `assembleRelease` 命令都带
  `-Pandroid.newDsl=false`。漏掉会触发 Flutter 插件 NPE。
- **证据**：`.github/workflows/ci.yml`；`docs/FLUTTER.md`。

## L04 WSL 构建走 Windows 工具链

- **原因**：WSL 侧只有 Java 25，Android SDK / Flutter 在 Windows 的 `C:\dev-toolchain`；
  `local.properties` 也是 Windows 路径。直接 `./gradlew` 可能拿到错误 JDK 或找不到 SDK。
- **规则**：项目根目录验证统一用 `~/bot/bin/wsl-gradle.sh`（内部 `wslpath` + `gradlew.bat`）。
  这个脚本缺失或 `cmd.exe` 不可用时，停下来报告，不要改成直接 `./gradlew` 硬跑。
- **证据**：`~/bot/TICK.md`；脚本本体 `~/bot/bin/wsl-gradle.sh`。

## L05 Flutter 验证在 Windows 侧做

- **原因**：WSL 没有 Flutter；`flutter/` 是应用唯一前端，Gradle 构建也依赖它。
- **规则**：动了 `flutter/` 时用 `FLUTTER_PROJECT=<repo>/flutter ~/bot/win-flutter.sh analyze`
  和 `... test`。只有环境不可用（找不到 Flutter / UNC 报错）才跳过，并在汇报里注明
  「flutter analyze/test 未跑（环境不可用），以 CI 构建为准」。
- **证据**：`AGENTS.md` §2；`~/bot/win-flutter.sh`。

## L06 禁止 `git add -A` / `git add .`

- **事故**：仓库根会落飞书附件 `attachments/`、构建产物、循环日志；`git add -A` 会把它们扫进提交。
- **规则**：先 `git add -u`，新增文件逐个显式 `git add <path>`；提交前 `git status` 确认
  没有 `attachments/`、APK、`jniLibs/`、`release-notes.md`、循环 state/日志。
- **证据**：`~/bot/TICK.md`；`.gitignore`。

## L07 CI 红灯不许合并 / 不许发版

- **规则**：PR 必须 `ci.yml` 通过才合并；`main` 的 `release.yml` 失败时先修或回滚，
  不要继续叠加提交。循环 Agent 只推 `loop/*` 分支开 PR，不直接推 `main`。
- **证据**：`.github/workflows/ci.yml`、`release.yml`。

## L08 不要手改版本号 / tag / Release

- **原因**：`release.yml` 在每次 push `main` 时自动生成 `versionName = 0.1.<run_number>`、
  `versionCode = 1000 + run_number`，并创建/更新 GitHub Release。
- **规则**：不要手动升版本、打 tag、发 Release；本地 `versionName` 由
  `localVersionName()` 推导（无 tag 时 `0.1.0-dev`），只是本地基线。
- **证据**：`AGENTS.md` §3。

## L09 真机项 CI 覆盖不了，不得宣称「已修复」

- **范围**：PRoot 启动、chroot、DNS、root 权限、Magisk、安装升级、设备文件操作。
- **规则**：循环只能报告「构建与单测通过 / MuMu 冒烟通过」；真机项必须标注
  「待人工真机验证」。不要用 CI 绿灯或 MuMu 绿灯推断 arm64/root 真机行为。
- **证据**：`AGENTS.md` §9；`docs/ARCHITECTURE.md` §8。

## L10 容器改名后硬链接工具会失效

- **事故**：容器目录改名后，`unzip` 等依赖硬链接的工具失效，CLI 无法更新。
- **规则**：改容器路径 / 安装目录 / 升级逻辑时，必须测试「旧容器 → 新容器」的升级路径，
  包括 `unzip`、硬链接、CLI 自更新。
- **证据**：commit `4d15061`（Android：修复容器改名后 unzip 等硬链接工具失效导致无法更新 CLI）。

## L11 bridge 启动失败时不要覆盖 admin-token

- **事故**：bridge 启动失败会覆盖已有的 `admin-token`，导致手机端配对失效。
- **规则**：token 只在不存在时生成；启动失败路径不得改写已有 token；相关改动补
  `bridge/test/auth.test.ts` / `pairing.test.ts`。
- **证据**：commit `53e27ee`（Android：修复 bridge 启动失败时覆盖 admin-token）。

## L12 并发推送必须加锁 + rebase

- **原因**：飞书循环、repo 循环、夜间循环可能同时产生提交；直接 `git push` 会互相拒绝，
  甚至覆盖对方工作。
- **规则**：所有推送走 `~/bot/loops/bin/push.sh <branch>`（`flock` 串行 + `fetch` + `rebase`）。
  禁止 `git push --force`；被拒绝时先 rebase，冲突就停下来报告。
- **证据**：`~/bot/loops/bin/push.sh`；`docs/LOOP.md`。

## L13 飞书长连接会频繁重连

- **现象**：`logs/listen.log` 里常见 `no close frame received or sent`，随后自动重连。
- **规则**：不要因为一次断连就重启 listener；夜审统计近 24h 重连次数，异常升高时检查
  Clash / fake-ip / `FEISHU_WS_PROXY`。`start_listener.sh` 已有崩溃自动重启。
- **证据**：`~/bot/logs/listen.log`；`~/bot/feishu_listen.py` 的 proxy 兼容代码。

## L14 新功能 / UI 改动留给人工

- **原因**：AI 不知道「大部分用户是否用得上」，也做不了审美判断；自动实现新功能容易范围膨胀。
- **规则**：循环只处理 bug、回归、构建失败、小修复。新功能、界面改动、产品取舍：
  回复说明并等待人工夜审，不直接开工。
- **证据**：`docs/LOOP.md` §1；yetone 维护 magpie 的公开做法。

## L15 MuMu x86_64 不能替代 arm64 / root 真机验证

- **原因**：MuMu 是 x86_64，能验证 Flutter UI、安装启动和大部分 JVM/Kotlin 逻辑；但
  PRoot 的 arm64 loader、chroot/Magisk、DNS、设备文件、真实升级路径与 arm64 真机不同。
- **规则**：`android-use` 冒烟只能写「MuMu 冒烟通过」；真机项标注「待真机验证」。
  不要用 MuMu 绿灯推断 arm64 / root 行为。
- **证据**：`AGENTS.md` §0、§9；`docs/ARCHITECTURE.md` §11。
