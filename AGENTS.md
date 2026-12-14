# Claudroid 开发规范

> 本文件是仓库唯一开发规范，人和所有 Agent 都从这里开始；冲突时以本文件为准。
>
> - `CLAUDE.md`：Claude Code 入口，只导入本文与 `LESSONS.md`，不重复内容。
> - `LESSONS.md`：跨会话错题本；改代码前先读顶部索引，再读与本次改动相关的条目。
> - `docs/subsystems/`：按子系统的薄路由页；改对应子系统前先读。
> - `docs/code-standards.md`：写/审代码的硬规范清单（含由 LESSONS 晋升的规则）。
> - `docs/ARCHITECTURE.md`：为什么这样实现（PRoot/chroot、W^X、stream-json、远程主机）。
> - `docs/AGENT_WORKFLOW.md`：需要分派 subagent 时的拆解、路由、交接模板。
> - `docs/LOOP.md`：常驻维护循环（飞书 / repo / janitor）。

## 入口路由（按任务取文档）

> 不要一次读完所有文档。先按任务选入口；`CLAUDE.md` 已导入本文与 `LESSONS.md`。
> 改代码前先看 `LESSONS.md` 顶部索引，按领域只读 0–2 条相关条目。

| 要做什么 | 先读 | 再读（需要时） |
| --- | --- | --- |
| 任何代码改动 | `LESSONS.md` 索引 + 相关条目 | `docs/code-standards.md` |
| 引擎 / PRoot / chroot / jail / CLI | `docs/subsystems/engine.md` | `docs/ARCHITECTURE.md` §2–9、§11 |
| OpenAI 兼容 / 协议翻译 | `docs/subsystems/proxy.md` | `docs/ARCHITECTURE.md` §10；`OpenAiMappingTest` |
| Kotlin 数据 / 会话 / 平台通道 | `docs/subsystems/app.md` | `docs/BRIDGE_CONTRACT.md`、`docs/BACKUP.md` |
| 新增 UI / 视觉改动 | `.claude/skills/compose-dev/SKILL.md`、`docs/DESIGN_SYSTEM.md` | `docs/DESIGN.md`、`app/src/main/java/app/claudroid/ui/theme/` |
| Flutter UI / 交互 | `docs/subsystems/flutter.md` | `docs/DESIGN_FLUTTER.md`、`docs/BRIDGE_CONTRACT.md` |
| bridge / 远程主机 | `docs/subsystems/bridge.md` | `docs/REMOTE_HOST.md`、`docs/BRIDGE_CONTRACT.md` |
| 构建 / CI / 发布 | `docs/subsystems/release.md` | `.github/workflows/` |
| 分派 subagent | `docs/AGENT_WORKFLOW.md` | — |
| 维护循环 | `docs/LOOP.md` | `~/bot/TICK.md` |

## 0. 环境（先确认你在哪）

### 构建 / 运行环境

- 开发机：WSL2（Linux 6.18，仓库 `~/project/claudroid`）+ Windows 11；Windows 工具链为
  JDK 25 LTS `C:\dev-toolchain\jdk`、Android SDK `C:\dev-toolchain\sdk`（platform 37.0 /
  build-tools 36.0.0）、Flutter 3.47.9 `C:\dev-toolchain\flutter`。
- WSL 只有 Java 25，**不直接跑 Gradle**；统一用 `~/bot/bin/wsl-gradle.sh`（`wslpath` +
  `gradlew.bat`，使用 Windows JDK 25 + SDK）。Flutter 用 `~/bot/win-flutter.sh`，
  `FLUTTER_PROJECT=<checkout>/flutter` 指定 checkout。
- `adb` 在 WSL：`/usr/bin/adb`（Android tools 37.0.0p1）；没有 `jq` / `shellcheck`，脚本不要依赖。

### 运行环境（App）

- 包名 `app.claudroid`，入口 `.MainActivity`（`FlutterActivity`）；
  `minSdk 26 / targetSdk 28 / compileSdk 37`，`targetSdk 28` 是 PRoot/jail 的前提。
- 无 root：Termux PRoot + Debian rootfs；有 root：`su` + busybox `chroot`。
- **Android 虚拟机**：MuMu 跑在 Windows 侧（x86_64，720×1280，API 30+）；WSL 通过
  `adb` 连接。先跑 `adb devices -l` / `~/project/android-use/bin/android-use devices` 确认
  （常用串口 `127.0.0.1:5555`）；没有设备就报告，不要假装验证。
- UI / 安装 / 升级冒烟用 `~/project/android-use/bin/android-use`（语义 UI 树，不靠截图）。
  首次先 `~/project/android-use/bin/android-use doctor`，companion 未安装时跑 `... setup`：

  ```bash
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ~/project/android-use/bin/android-use app launch app.claudroid
  ~/project/android-use/bin/android-use observe
  ~/project/android-use/bin/android-use logs --package app.claudroid --crashes
  ```

  视觉验收才截图：`~/project/android-use/bin/android-use shot --annotate --path /tmp/ui.png`。
- MuMu 是 x86_64：arm64、root/chroot、DNS、Magisk、安装升级的真机行为不能完全覆盖；
  只能写「构建与单测通过 / MuMu 冒烟通过」，真机项标「待真机验证」。

### 部署环境

- 本地 debug：`assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk` → `adb install -r ...`。
- CI 发布：push `main` → `release.yml` 生成 `claudroid-<version>.apk` + `.sha256` 和 GitHub
  Release；版本由 CI 计算。
- 远程主机：`bridge/` 的 `claudroid-bridge`（Node 20+），默认 `127.0.0.1:8787`；npm 发布由
  `bridge-release.yml` 负责，systemd 用户单元与隧道见 `bridge/README.md`、`bridge/deploy/install.sh`。
- 常驻维护：`~/bot`（tmux `listen / feishu / repo / janitor`），详见 `docs/LOOP.md`。

## 1. 项目范围

- `app/`：Android 客户端；Kotlin 引擎、数据层、会话逻辑、平台通道。
- `flutter/`：add-to-app 模块，Gradle 构建必需；应用界面由 Compose 前端承载
  （`app/src/main/java/app/claudroid/ui/`，见 `docs/DESIGN.md`），Dart 侧保留通道与历史界面。
- `tools/`：构建期工具，尤其是 `fetch-proot.py`。
- `bridge/`：主机侧守护进程（TypeScript / Node 20+），单独构建、测试、npm 分发。
- `.github/`：PR 检查与 push main 自动发版。
- `prototype/`：Compose 时期的历史原型；当前视觉以 `docs/DESIGN_FLUTTER.md` 与截图为淮。
- 生成物不提交：`jniLibs/`、APK、`dist/`、`build/`、`local.properties`、`attachments/`。

## 2. 标准工作流

1. 按顶部路由读对应子系统文档与 `LESSONS.md` 索引相关条目；再读相关代码，确认现有实现方式。
2. 只改必要文件；保持现有风格；不夹带无关重构。
3. 可测试的纯逻辑（协议翻译、路径/参数拼装、解析、设置迁移）必须补单测。
4. 按 §2.3 的验证矩阵跑对应命令。
5. 提交前 `git status` 确认只有预期文件；完成后直接 commit + push `main`
   （长期授权），推送走 `~/bot/loops/bin/push.sh main`（加锁 + rebase）。
6. 验证失败不提交；修不好就如实说明失败项和原因。不要用 `--no-verify`、跳过测试、
   删测试或改 CI 阈值来「通过」。

### 2.1 Agent 工作流

- **默认不自动分派**：只有用户当次明确要求（「派给子代理」「用 subagent」）才启动
  subagent；否则主会话直接实现。
- **例外**：飞书开发循环的 `~/bot/TICK.md` 已获操作者长期授权，可自行分派；其约束优先于本节。
- 用户要求分派时，主会话只做需求拆解、模块路由、并行调度、结果汇总、验证与提交，
  不直接写实现；subagent 不 commit/push，也不能再 spawn。
- 路由、成本分层、brief 模板、交接节奏见 `docs/AGENT_WORKFLOW.md`（唯一详细版本）。

### 2.2 成本分层

一句话：审美 / 协议 / 架构判断留给强模型，机械实现与例行验证交给低成本模型；
详细规则见 `docs/AGENT_WORKFLOW.md`，本节不再重复。

### 2.3 验证矩阵

| 改动范围 | 命令 | 在哪跑 |
| --- | --- | --- |
| Android / Kotlin | `~/bot/bin/wsl-gradle.sh testDebugUnitTest assembleDebug -Pandroid.newDsl=false` | WSL，委托 Windows |
| UI 设计字面量 | `python3 tools/check-design-literals.py` | WSL（纯 Python） |
| Flutter | `FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh analyze` / `test` | WSL → Windows |
| bridge | `cd bridge && npm ci && npm test && npm run build` | WSL（Node 22） |
| 发版脚本 | `bash -n .github/scripts/release-notes.sh` | WSL |
| Android VM | `adb devices -l`；`adb install -r ...`；`~/project/android-use/bin/android-use app launch app.claudroid`；`... observe / wait / logs` | WSL + MuMu |
| CI | PR 跑 `ci.yml`；push `main` 跑 `release.yml` | GitHub Actions |

- `-Pandroid.newDsl=false` 必须在命令行（Flutter 插件 + AGP 9 兼容开关）；CI/原生
  Linux/Windows 用 `./gradlew`，本地 WSL 一律走 helper。
- 首次或 `tools/fetch-proot.py` 变更后先 `python3 tools/fetch-proot.py --all`；`pubspec`
  变更后先 `FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh pub get`
  （Windows/原生可直接 `cd flutter && flutter pub get`）。
- WSL/UNC 构建若报 `UNC path is missing hostname`，`wsl-gradle.sh` 会自动清理 depfile；
  手工构建时删掉 `flutter_build.d` 重跑。这是环境问题，不要改仓库代码。
- 区分「环境问题」与「代码问题」；环境偶发失败可重试一次并注明，代码问题必须修。

## 3. 版本与发布

- **不要手动升版本号、打 tag、发 Release。** 本地 `versionName` 由 `localVersionName()`
  推导（无 tag 时 `0.1.0-dev`），只是本地基线。
- push `main`（命中 `app/**`、`flutter/**`、`tools/**`、Gradle 或工作流路径）时，
  `release.yml` 会：生成 `versionName = 0.1.<run_number>`、`versionCode = 1000 + run_number`；
  装 Flutter 3.47.9；跑单测 + `assembleRelease`；上传 APK + sha256；创建/更新 Release。
- 纯文档改动不命中路径，不会发版；不要为了发版改无关文件。
- `bridge/` 单独测试与分发，不进入 App 发版路径；npm 版本由 `bridge-release.yml` 计算。
- 签名密钥只放 GitHub Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、
  `ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。没有密钥时 CI 用 debug key 签名。
- PR 只跑 `ci.yml`（测试 + debug APK），不发版。

## 4. Commit message 规范

- 标题：`Android：一句话总结`；CI/文档可用 `CI：`、`文档：`。
- 标题写用户能看懂的变化，不要写「修改代码」「update」。
- 正文用 `-` 列表写具体改动；单 commit 发版时正文原样进入 Release notes。
- 不要写版本号；不要提交生成物。
- Agent 支持署名时固定用 `Co-Authored-By: Claude Code <noreply@anthropic.com>`。

## 5. 引擎与运行环境（必须理解）

> 详细设计、事故与排查见 `docs/ARCHITECTURE.md` 第 2–9、11 节；这里只列不可破坏的语义。
> 改引擎前先读 `docs/subsystems/engine.md`。

- 官方 Claude Code 2.x 是 **glibc 原生二进制**，不需要 Node；Debian 13 rootfs 提供 glibc，
  CLI 在 `/opt/claude/<version>/claude`。rootfs 校验 OCI sha256，npm 校验
  `dist.integrity`（sha512），apt 走镜像时依赖 Debian 仓库签名；缺失校验就拒绝安装。
- Android 10+ 对 `targetSdk >= 29` 禁止 exec 应用数据目录里的文件（W^X）。本项目
  **故意保持 `targetSdk 28`**；不要随手升，升之前必须证明 PRoot、容器内二进制仍能执行。
- 免 root：`ProotRunner` 用 `jniLibs` 里的 Termux PRoot + loader + libtalloc +
  libandroid-shmem，把 `filesDir/engine/jail` 当 rootfs；`LD_LIBRARY_PATH` 指向
  `nativeLibraryDir`。
- 有 root：`su` + Magisk busybox `chroot` 到 `/data/adb/claudroid`；bind `/dev`、`/dev/pts`、
  `/proc`、`/sys`、`/system`、`/data`、`/sdcard`，`/dev/pts` 必须单独 bind。没有
  `chroot(1)` 时降级为 `su` 下跑 PRoot。不要为了省事删掉这些 bind。
- **删除 jail 必须先卸载 bind 挂载**：所有路径走 `RootExec.deleteJail()`（白名单校验 →
  `/proc/mounts` 收集并 `umount -l` → `rm -rf` → 断言目录消失）。禁止直接 `rm -rf <jail>`；
  真机上已造成过一次数据清空。
- 每个 turn 一个进程，`--resume <session-id>` 续上下文；不要改成常驻 PTY。
- PRoot 组件由 `tools/fetch-proot.py` 构建期下载并改写 `libtalloc.so.2` 的 DT_NEEDED；
  不要提交进仓库。

## 6. 接口与代理

> 协议坑与映射细节见 `docs/ARCHITECTURE.md` 第 10 节；这里只列硬规则。
> 改代理前先读 `docs/subsystems/proxy.md`。

- Anthropic 兼容：CLI 直接请求用户配置的 Base URL（不要带 `/v1`）。
- OpenAI 兼容：`OpenAiProxy` 在本机 loopback 起 NanoHTTPD，双向翻译 Messages <-> Chat
  Completions（文本、图片、tool_calls、stream、reasoning）；`stream` 原样转发，非流式不能强制 `true`。
- 上游 401/403/429/400 映射回 Anthropic 错误语义，不要一律 500。
- 本地/内网端点允许空 Key；不要发送空的 `Authorization: Bearer `。
- 真实 Key 只留在代理进程；CLI 只拿占位 token；日志不记录 Key。
- 协议字段变化必须在 `OpenAiMappingTest` 补纯函数测试。

## 7. 代码约定

> 写/审代码前先读 `docs/code-standards.md`；下面是摘要，冲突时以本文为准。

- Kotlin official style；Flutter 只用 `prism_ui`，不 import Material；视觉细则见 `docs/DESIGN_FLUTTER.md`。
- 新增 UI / 视觉改动前先读 `docs/DESIGN_SYSTEM.md`；Compose UI 代码禁止设计字面量
  （`Color(0x…)`、`.dp`、`.sp`、数字圆角），令牌文件与 `tools/design-literals-allowlist.txt`
  的存量清单除外；提交前跑 `python3 tools/check-design-literals.py`。
- 玻璃节点必须由外层普通 `Box` 管尺寸/偏移，内层只用 `fill` 类修饰符再接 `glassSurface`：
  几何由外层决定、玻璃只填充已定尺寸的节点；`glassSurface` 必须保留调用方的修饰符链
  （2026-12 曾因丢链使胶囊/按钮塌缩，`GlassSurfaceSizingTest` 守护）。
- 注释解释「为什么」；不引入新的运行时依赖 / UI 框架，确有必要先征求用户同意。
- 设置持久化 key 修改必须向后兼容（如 `root_enabled` -> `engine_mode`），读取失败安全回退。
- 流式 UI 自动滚底；用户上翻后不强行拉回；错误提示给下一步操作，不只给报错码。
- 会话 JSON 读取失败不能让列表崩掉；崩溃遗留的 `streaming` / `running` 状态在打开会话时修复。

## 8. 安全与隐私

- 仓库和日志绝不能出现 API Key、Cookie、keystore、`.env`、签名密码；示例用占位符。
- root + `完全放行` 等于把 root shell 交给模型；默认保持 `AUTO`，不要默认把 `/data` 暴露给不可信模型。
- 下载的 npm / rootfs / Termux 产物必须校验完整性；外部响应视为不可信输入，解析前判空、限长。
- 远程主机：设备令牌用 Android Keystore 加密后存 `filesDir/hosts/hosts.json`；远程会话只使用
  主机自己的 Claude 登录 / API Key / Base URL / 模型配置，手机不得发送本机 Key、`extraEnv` 或代理设置。
- daemon 默认只绑定 `127.0.0.1`；文件 RPC 路径必须 `realpath` 后复查在 `roots` 内；权限默认拒绝、
  超时/断连即拒绝；token、配对码、prompt 不写日志。

## 9. 测试

- 新增/修改纯逻辑必须补单测：Kotlin `app/src/test/**`；Flutter `flutter/test/**`；
  daemon `bridge/test/**`（vitest）；对应命令全量通过（Android 命令均带 `-Pandroid.newDsl=false`）。
- 不 mock 网络「凑覆盖率」；用真实响应样例喂纯解析函数；不删除、不跳过已有测试。
- 真机项（PRoot 启动、chroot、DNS、root、安装升级）CI 覆盖不了；改到相关路径时在 Android VM
  上用 `android-use` 冒烟，并记录结果与未覆盖项。

## 10. 提交前自查清单

- [ ] 只改必要文件；提交内容/密钥/版本号符合 §4、§8、§11。
- [ ] 按 §2.3 验证通过；新增纯逻辑有测试，未删/跳测试。
- [ ] 真机项标「待真机验证」，未把 MuMu 冒烟说成 arm64/root 已验证。

## 11. 自主维护循环（loop）

- 运行手册 `docs/LOOP.md`；规则库 `LESSONS.md`（索引 + 晋升/退役机制）；三个循环：飞书 / repo / janitor。
- repo / janitor 只推 `loop/*` 开 PR；飞书循环按长期授权可推 `main`；禁止 force push，推送走 `push.sh`。
- 禁止 `git add -A`；不得提交 `attachments/`、APK、`jniLibs/`、`release-notes.md`、state/日志/密钥。
- 新功能、UI/UX、产品取舍留人工；循环只修 bug/回归/构建失败；先 `observe`，稳定后 `pr`，一周后再议 `auto-merge`。
- 真机项只能报「构建与单测通过 / MuMu 冒烟通过」；LESSONS 只写候选，人工夜审合入；PR 必须 CI 绿。
