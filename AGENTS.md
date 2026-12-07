# Claudroid 开发规范

> 本文件是仓库唯一的开发规范，适用于人类和所有 AI Agent。
> `CLAUDE.md`、`.github/copilot-instructions.md` 只是各工具的入口；规则冲突时以本文件为准。

## 1. 项目范围

- `app/`：Android 客户端。Kotlin 引擎、数据层、会话逻辑与平台通道都在这里。
- `flutter/`：add-to-app 模块，**应用唯一的前端**（`release.yml` 与本地构建都会包含它）。
  业务逻辑仍全在 Kotlin，Dart 只做界面。
- `tools/`：构建期工具，尤其是 `fetch-proot.py`（把 Termux PRoot 打成 `lib*.so`）。
- `bridge/`：主机侧守护进程 `claudroid-bridge`（TypeScript / Node 20+），供「远程主机」
  功能使用；不参与 Android 构建，单独构建、测试与分发。协议与部署见
  `docs/REMOTE_HOST.md`、`docs/BRIDGE_CONTRACT.md` §6.9。
- `.github/`：PR 检查与 push main 自动发版。
- `prototype/`：Compose 时期的高保真原型，作为历史交互参考；当前视觉以
  `docs/DESIGN_FLUTTER.md` 与 `docs/screenshots/` 为准。
- `dist/`、`app/build/`、`app/src/main/jniLibs/` 是生成物，不要提交。

## 2. 标准工作流

1. 读相关代码、`docs/ARCHITECTURE.md`、`LESSONS.md` 与本文，确认现有实现方式。
2. 只改必要文件，保持现有风格，不夹带无关重构。
3. 可测试的纯逻辑（协议翻译、URL/参数拼装、解析、设置迁移）必须补单元测试。
4. 本地验证：

   ```bash
   python3 tools/fetch-proot.py --all      # 首次或脚本变更后
   cd flutter && flutter pub get           # 首次或 pubspec 变更后
   cd .. && ./gradlew testDebugUnitTest assembleDebug -Pandroid.newDsl=false
   ```

   动了 `flutter/` 时再跑（WSL 没有 Flutter，改在 Windows 侧执行）：

   ```bash
   cd flutter && flutter pub get && flutter analyze && flutter test
   ./gradlew testDebugUnitTest assembleDebug -Pandroid.newDsl=false
   ```

   所有 Gradle 构建都包含 Flutter 模块，需要 `flutter.sdk`（见 `docs/FLUTTER.md`）。
   `-Pandroid.newDsl=false` 只能在命令行传，原因见 `docs/FLUTTER.md`。

   改了 `bridge/` 时再跑：

   ```bash
   cd bridge && npm ci && npm test && npm run build
   ```

   改了发版脚本时再跑：

   ```bash
   bash -n .github/scripts/release-notes.sh
   ```

5. 提交前 `git status` 确认只有预期文件。
6. 完成后**直接 commit 并 push `main`**，无需询问或等待用户指示（已长期授权）；push 后 CI 会自动构建并发布 Release。验证失败或高风险破坏性改动仍先停下说明。

**验证失败时不要提交。** 先修复；修不好就如实说明失败项和原因。不要用 `--no-verify`、跳过测试、删测试或改 CI 阈值来「通过」。

### 2.1 Agent 工作流

- **不要自动启动 subagent**：只有用户在当次需求里明确要求分派（如「派给子代理」「用 subagent」）时才启动，否则主会话直接实现。
- 用户要求分派时，主会话只负责需求拆解、模块路由、并行调度、结果汇总、验证与提交，不直接写实现。
- 按改动范围路由：`engine/`（非 `openai/`）→ `engine-dev`；`remote/`、`bridge/` →
  `engine-dev`（远程协议/daemon）；`chat/`、`app/src/main/java/app/claudroid/bridge/`、
  `flutter/lib/`、`flutter/test/` → `compose-ui`（设计）或 `ui-impl`（按 spec 实现）；
  `engine/openai/` → `proxy-dev`；Gradle、CI、`tools/` → `build-release`；例行构建/测试 → `qa-build`；高风险深度审查 → `qa-reviewer`。
- 跨领域任务并行分派互不重叠的部分，由主会话汇总；subagent 不自行 commit/push，也不能再 spawn 子 agent。
- 纯问答、纯文档更新或一行以内的紧急修复可由主会话直接处理，但要在回复里说明。

### 2.2 成本分层与交接（重要）

（仅在用户要求分派时启用；用户没要求时主会话直接实现，不分派）

目标：把「审美判断」留给强模型，把「机械实现/验证」交给低成本模型，避免一个代理从设计一路做到发版。

- **需求先冻结**：主会话先写一页 brief（目标、非目标、文件范围、验收标准、验证命令），中途不追加需求；
  需要追加时先更新 brief，再让代理继续。
- **设计负责人**：`compose-ui` 定共享 token、信息层级、材质与动效，并做最终 2–3 张关键截图评审；
  需要拆分的机械实现交给 `ui-impl`，按 `docs/DESIGN_FLUTTER.md` 与 brief 执行，不自行做审美决策。
- **实现代理**：每个批次只跑 `flutter analyze`；Kotlin 侧只跑 `compileDebugKotlin`；只读定位问题，避免整文件读取 1000 行以上的文件；
  纯逻辑补 `app/src/test/**` 或 `flutter/test/**` 单测。
- **验证代理**：`qa-build`（Haiku）统一跑 `testDebugUnitTest assembleDebug -Pandroid.newDsl=false`、`git status`/diff、
  AGENTS 硬性检查，只回传失败尾部；不读截图、不做视觉判断。
- **截图与点按**：只由设计负责人在最终验收时做，覆盖浅/深色关键界面；不要每改一步就安装、点按、截图。
- **修复回流**：验证失败 → 主会话把具体失败信息发回对应实现代理 → 再跑 `qa-build`；通过后才 commit/push。
- 交接模板与示例见 `docs/AGENT_WORKFLOW.md`。

## 3. 版本与发布（重要）

- **不要手动升版本号、打 tag、发 Release。** `app/build.gradle.kts` 里的 `1.1.0` 只是本地基线。
- `.github/workflows/release.yml` 在每次 push `main`（命中 `app/**`、`flutter/**`、`tools/**`、Gradle 或工作流路径）时：
  1. 生成 `versionName = 0.1.<run_number>`、`versionCode = 1000 + run_number`；
  2. 装 Flutter 3.47.9、`flutter pub get`，以 `-Pandroid.newDsl=false` 跑单元测试、`assembleRelease`；
  3. 上传 `claudroid-<version>.apk` + `.sha256`；
  4. 用 commit 生成 release notes，并创建/更新 GitHub Release。
- 纯文档改动不命中路径，不会发版；不要为了发版去改无关文件。`bridge/` 单独测试与分发，
  不进入 App 的发版路径；其 npm 发布由 `bridge-release.yml` 通过 npm trusted publishing
  自动完成，版本由 CI 计算，不要手动升版本或手动发布（一次性 npmjs.com 配置见
  `bridge/README.md`）。
- 签名密钥只放在 GitHub Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、
  `ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。没有密钥时 CI 用 debug key 签名，仍可侧载。
  仓库里绝不能出现 keystore / 密码。
- PR 只跑 `ci.yml`（测试 + debug APK 构建），不发版。

## 4. Commit message 规范

Release notes 直接从 commit 生成，所以 commit 就是发布说明：

- 标题格式：`Android：一句话总结`。CI/文档改动可用 `CI：`、`文档：`。
- 标题写用户能看懂的变化，不要写「修改代码」「update」。
- 正文用 `-` 列表写具体改动；单 commit 发版时正文会原样进入 Release notes。
- 多 commit 时脚本按「新增/添加/支持」「修复/修正/解决」「优化/调整/重构」等关键词归类。
- 不要写版本号；不要提交生成物（APK、`release-notes.md`、`jniLibs/` 已忽略）。
- Agent 如果支持署名，Claude Code 固定用 `Co-Authored-By: Claude Code <noreply@anthropic.com>`。

## 5. 引擎与运行环境（必须理解）

- 官方 Claude Code 2.x 的 Linux 包是 **glibc 原生二进制**，不需要 Node；容器的 glibc
  直接满足它，不再需要 musl loader。
- 运行时是一个 **Debian rootfs 容器**：安装时从 OCI registry 拉官方的
  `debian:13` layer（sha256 摘要钉死在 `Registry.kt`），解包成容器，再用 apt 装
  bash / git / grep / coreutils / sed / awk / tar / gzip / xz / curl / ca-certificates /
  less；top / ps / ip 等常用工具由 apt 的 procps / psmisc / iproute2 安装。
  CLI 放在 `/opt/claude/<version>/claude`。
  - 官方 `registry-1.docker.io` 不可达时回退 DaoCloud 镜像；两者都按同一摘要校验，
    镜像不能替换字节。
  - 旧的 Alpine 安装没有 `rootfsVersion`，会被判定为不健康并自动重装。
- 国内网络默认走镜像：npm 元数据与 CLI 平台包先试 npmmirror（失败回退
  registry.npmjs.org）；容器 apt 默认只用 aliyun 镜像，`apt-get update` 失败时由
  provisioning 脚本把 `debian.sources` 改写为 `deb.debian.org` 再重试（deb822 的多个
  URI 会被 apt 当成多个源同时抓取，不是按请求回退）。镜像不能绕过校验：npm 仍校验
  `dist.integrity`（sha512），rootfs 仍校验 OCI 摘要；缺失 integrity 时拒绝安装。
- Android 10+ 对 `targetSdk >= 29` 禁止 exec 应用数据目录里的文件（W^X）。本项目
  **故意保持 `targetSdk 28`**，和 Termux / dsh-Go 同一策略。不要随手升 targetSdk；
  升之前必须先证明 PRoot、容器内二进制仍能执行。
- 免 root：`ProotRunner` 用 jniLibs 里的 Termux PRoot + loader + libtalloc +
  libandroid-shmem，把 `filesDir/engine/jail` 当 rootfs 跑。
  `LD_LIBRARY_PATH` 必须指向 `nativeLibraryDir`，否则 `libproot.so` 找不到
  `libtalloc.so` / `libandroid-shmem.so`。
- 有 root：`Toolchain` 用 `su` 把容器组装到 `/data/adb/claudroid`，`ClaudeEngine`
  用 Magisk busybox `chroot` 启动；没有 `chroot(1)` 时降级为 `su` 下跑 PRoot。
  Root 模式会把宿主 `/dev`、`/dev/pts`、`/proc`、`/sys`、`/system`、`/data`、`/sdcard`
  bind 进容器，这是「Agent 能操作设备」的能力来源，不要为了省事删掉。`/dev/pts` 必须
  单独 bind：devpts 是 `/dev` 下的独立挂载，漏掉它 guest 里的 `script(1)` 无法创建 PTY。
- **删除容器目录前必须先卸载 bind 挂载**：chroot 包装脚本把宿主目录挂进 jail 后，挂载
  在进程退出后仍然存在；此时 `rm -rf` 会穿过挂载点删掉宿主 `/dev`、`/data`（已在真机
  上造成过一次数据清空事故）。所有删除 jail 的路径必须走 `RootExec.deleteJail()`：
  白名单校验 → 从 `/proc/mounts` 收集 jail 下挂载并 `umount -l` → `rm -rf` → 断言目录
  已消失。禁止直接 `rm -rf <jail>`。
- 每个 turn 一个进程，靠 `--resume <session-id>` 续上下文。不要改成常驻 PTY。
- PRoot 组件由 `tools/fetch-proot.py` 在构建期下载并改写 `libtalloc.so.2` 的
  DT_NEEDED；不要把它们提交进仓库。

## 6. 接口与代理

- Anthropic 兼容：CLI 直接请求用户配置的 Base URL（不要带 `/v1`）。
- OpenAI 兼容：`OpenAiProxy` 在本机 loopback 起 NanoHTTPD，做 Messages
  <-> Chat Completions 的双向翻译（文本、图片、tool_calls、stream、reasoning）。
  - 请求的 `stream` 值必须原样转发；非流式请求不能强制 `stream=true`。
  - 上游 HTTP 状态要映射回 Anthropic 错误语义（401/429/400…），不要一律 500。
  - 本地/内网端点（Ollama、LM Studio）允许空 API Key；不要发送
    `Authorization: Bearer ` 这种空头。
  - 真实 Key 只留在代理进程；CLI 只拿占位 token。
- 任何协议字段变化都要在 `OpenAiMappingTest` 里补纯函数测试。

## 7. 代码约定

- Kotlin official style；Flutter 前端只用 `prism_ui`（不要 import Material）。视觉以暖纸色 +
  陶土橙为准，细则见 `docs/DESIGN_FLUTTER.md`。
- 注释解释「为什么」，不复述代码；模块顶部保留用途说明。
- 不引入新的运行时依赖 / UI 框架；确有必要先征求用户同意。
- 设置持久化 key 修改必须向后兼容（例如 `root_enabled` -> `engine_mode` 的迁移），
  读取失败要能安全回退。
- 流式 UI 必须自动滚动到底部；用户手动上翻后不要强行拉回。
- 错误提示要给下一步操作，而不只是报错码。
- 会话 JSON 读取失败不能让整个列表崩掉；崩溃遗留的 `streaming` / `running` 状态要在
  打开会话时修复。

## 8. 安全与隐私

- 仓库里绝不能出现 API Key、Cookie、keystore、`.env`、签名密码。示例用占位符。
- 不记录用户 Key；日志里只出现模型名、版本号、退出码。
- root + `完全放行` 等于把 root shell 交给模型。默认保持 `AUTO`，只在用户明确需要时
  使用 Root 模式；不要默认把 `/data` 暴露给不可信模型。
- 下载的 npm / Debian rootfs（OCI layer sha256）/ Termux 产物必须做完整性校验
  （sha512 / sha256 摘要）。
- 外部响应视为不可信输入；解析前判空、限长。
- 远程主机：设备令牌用 Android Keystore 加密后存 `filesDir/hosts/hosts.json`，不进
  `hostsJson`、日志、备份归档或系统备份；远程会话**只使用主机自己的** Claude 登录 /
  API Key / Base URL / 模型配置，手机不得发送本机 Key、`extraEnv` 或代理设置。
- daemon 默认只绑定 `127.0.0.1`；文件 RPC 的每条路径都必须 `realpath` 后复查在
  `roots` 内；权限默认拒绝、超时/断连即拒绝；token、配对码、prompt 不写日志。

## 9. 测试

- 新增/修改纯逻辑必须补单测：Kotlin 放 `app/src/test/**`，Flutter 纯函数放 `flutter/test/**`，
  daemon 放 `bridge/test/**`（vitest），并保证对应的 `testDebugUnitTest` /
  `flutter test` / `npm test` 全量通过。
- 不 mock 网络「凑覆盖率」；把真实响应样例喂给纯解析函数。
- 不删除、不跳过已有测试。
- 真机验证项（PRoot 启动、chroot、DNS）无法在 CI 覆盖，改到相关路径时要在设置页
  自检并记录结果。

## 10. 提交前自查清单

- [ ] 只改了必要文件；没有提交 `jniLibs/`、APK、keystore
- [ ] `./gradlew testDebugUnitTest assembleDebug -Pandroid.newDsl=false` 通过
- [ ] 改了 `flutter/` / `bridge/` 时 `flutter analyze`、`flutter test`、`npm test`、
      `npm run build` 通过
- [ ] 新纯逻辑有测试；没有删/跳过测试
- [ ] 没有手改版本号、tag、Release
- [ ] commit 标题/正文可直接作为 Release notes
- [ ] 没有把 API Key / 签名密码写进代码或日志

## 11. 自主维护循环（loop）

仓库有一套常驻维护循环，运行手册见 [`docs/LOOP.md`](docs/LOOP.md)。循环 Agent 除了本文，
还必须先读 [`LESSONS.md`](LESSONS.md)。

- **三个循环**：飞书开发循环（用户消息）、repo 维护循环（issue / PR / CI）、
  janitor 夜间循环（巡检 / 清理建议 / LESSONS 候选）。
- **分支边界**：repo / janitor 循环只推 `loop/*` 分支并开 PR，**不直接推 `main`**；
  飞书开发循环按操作者长期授权可以直接推 `main`。
- **提交边界**：禁止 `git add -A` / `git add .`；不得提交 `attachments/`、APK、
  `jniLibs/`、`release-notes.md`、循环 state / 日志、任何密钥。推送统一走
  `~/bot/loops/bin/push.sh`（加锁 + rebase），禁止 force push。
- **自动化边界**：新功能、界面改动、UI/UX、产品取舍留给人工；循环只处理 bug、回归、
  构建失败和小修复。当前先跑 `observe`；稳定后切 `pr`，`auto-merge` 至少观察一周后再考虑。
- **真机边界**：PRoot / chroot / DNS / 权限 / 安装升级等真机项 CI 覆盖不了，循环只能
  报告「构建与单测通过」，不得宣称真机已修复。
- **规则沉淀**：循环只能把候选规则写到 `~/bot/out/lessons-proposal.md`；`LESSONS.md`
  由人工夜审确认后追加。
- **CI 门禁**：PR 必须 `ci.yml` 绿才合并；`main` 的 `release.yml` 红灯时先修或回滚，
  不要继续叠加提交。
