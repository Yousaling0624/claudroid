# 代码硬规范

> 写代码 / 审代码前读；与 `AGENTS.md` 冲突时以 `AGENTS.md` 为准。
> 本文只放跨子系统、必须逐项检查的规则；子系统语义看 `docs/subsystems/`，历史事故看 `LESSONS.md`。

## 1. 不可破坏的硬约束

- [ ] `targetSdk = 28` 不改；升级前必须证明 PRoot、容器内二进制、CLI 仍可执行（L02、`AGENTS.md` §5）。
- [ ] 删除 jail 只走 `RootExec.deleteJail()`：白名单 → 收集 `/proc/mounts` 并 `umount -l` →
      `rm -rf` → 断言目录消失；禁止直接 `rm -rf <jail>`（L01、`AGENTS.md` §5）。
- [ ] Gradle 命令一律带 `-Pandroid.newDsl=false`；WSL 一律走 `~/bot/bin/wsl-gradle.sh`（L03、L04）。
- [ ] 不手改版本号 / tag / Release；版本由 `release.yml` 生成（L08、`AGENTS.md` §3）。
- [ ] 不提交 `jniLibs/`、APK、`build/`、`local.properties`、`attachments/`、keystore、`.env`
      （`AGENTS.md` §1、§8）。
- [ ] 不 `git add -A` / `git add .`；先 `git add -u`，新文件逐个显式添加（L06）。
- [ ] 验证通过后直接 commit 并推送到 GitHub `main`（长期授权，每次都要推送，不等用户提醒）；
      不 force push；主 checkout 走 `~/bot/loops/bin/push.sh main`，worktree 快进推送
      `git push origin HEAD:main`（L12、`AGENTS.md` §2）。
- [ ] 不删 / 不跳测试，不改 CI 阈值来「通过」；验证失败不提交（`AGENTS.md` §2、§9）。
- [ ] 密钥只放 GitHub Secrets；仓库、日志、回复里不出现真实 Key / token / App Secret（`AGENTS.md` §8）。

## 2. Kotlin / Android

- official Kotlin style；注释解释「为什么」，不复述代码。
- 新增 UI 前读 `docs/DESIGN_SYSTEM.md`。Compose UI 代码禁止 `Color(0x…)`、`.dp`、`.sp`
  和数字圆角；布局尺寸/颜色只取 `ClaudroidTheme` 令牌。`ui/theme/**` 与
  `ui/glass/GlassTokens.kt` 是定义处；其余未迁移文件只能留在
  `tools/design-literals-allowlist.txt`，新代码不得加入。提交前跑
  `python3 tools/check-design-literals.py`。
- 玻璃分层：根 `rememberLayerBackdrop()` + `glassSource` 给页面取样；chrome / 弹层是它的
  sibling。几何由外层普通 `Box` 决定、内层只 `fill` 再接材质；`glassSurface` 必须保留调用方
  修饰符链（2026-12 曾因丢链使胶囊/按钮塌缩，`GlassSurfaceSizingTest` 守护）。
- 设置持久化 key 修改必须向后兼容（如 `root_enabled` → `engine_mode`），读取失败安全回退。
- 会话 JSON 读取失败不能让列表崩掉；崩溃遗留的 `streaming` / `running` 状态在打开会话时修复。
- 纯逻辑（协议翻译、路径/参数拼装、解析、设置迁移）必须补 `app/src/test/**` 单测。
- 协议字段变化必须在 `OpenAiMappingTest` 补纯函数测试；用真实响应样例喂纯解析函数。

## 3. Compose UI

- 视觉细则看 `docs/DESIGN_SYSTEM.md`，禁止设计字面量。
- 流式 UI 自动滚底；用户上翻后不强行拉回；错误提示给下一步操作，不只给报错码。

## 4. 接口与安全

- Anthropic 兼容：CLI 直接请求用户配置的 Base URL（不带 `/v1`）。
- OpenAI 兼容：`stream` 原样转发，非流式不能强制 `true`；上游 401/403/429/400 映射回
  Anthropic 错误语义，不要一律 500。
- 本地/内网端点允许空 Key；不要发送空的 `Authorization: Bearer `。
- 真实 Key 只留在代理进程；CLI 只拿占位 token；日志不记录 Key。
- 远程主机只使用主机自己的 Claude 登录 / API Key / Base URL / 模型配置；手机不得发送本机 Key、
  `extraEnv` 或代理设置。
- daemon 默认只绑定 `127.0.0.1`；文件 RPC 路径必须 `realpath` 后复查在 `roots` 内；
  权限默认拒绝、超时/断连即拒绝。

## 5. 由 LESSONS 晋升的规则

> 同一教训在 3 个不同日期出现后，由人工夜审从 `LESSONS.md` 晋升到这里；保留来源 ID。

（暂无）
