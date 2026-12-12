# 远程主机

远程主机让 Claude Code 在**另一台机器**上执行，手机继续做完整界面：流式对话、工具卡片、
逐条权限确认、远端文件浏览与附件上传。本地 PRoot 引擎仍完全可用，两种会话可以并存。

- 主机装 [`claudroid-bridge`](../bridge/) 守护进程（Node 20+）。
- 手机通过 `docs/BRIDGE_CONTRACT.md` §6.9 的 `hosts.*` 方法配对、管理主机。
- 网络可达性由守护进程托管的 **Cloudflare Tunnel** 提供，也可以直接用局域网地址或自己的反代。
- **远程会话只使用主机上的 Claude 登录 / API Key / Base URL / 模型配置。** 手机不发送自己的
  Key、Base URL、`extraEnv` 或代理设置。

## 1. 链路

```
Flutter UI
  └─ MethodChannel / EventChannel
Kotlin
  ├─ ChatController → RemoteTurnBackend → RemoteClient（HTTP + SSE / 长轮询）
  └─ RemoteHostManager / RemoteHostStore / SecretBox
主机
  ├─ claudroid-bridge
  │    ├─ 配对、Bearer 鉴权、文件 RPC、权限转发、隧道监督
  │    └─ @anthropic-ai/claude-agent-sdk → 主机的 Claude Code
  └─ cloudflared（可选）
```

命令走普通 POST，事件优先走 `GET /v1/events` 的 SSE 长连接；daemon 把 CLI 的 `stream-json`
行原样转发，Kotlin 侧继续用同一套 `StreamParser`，所以本地/远程的文本、思考、工具卡片
行为一致。

**Cloudflare Quick Tunnel 会缓冲 `text/event-stream`**（官方不支持 SSE），隧道下 SSE 请求
能拿到 200 但永远收不到 body。App 在回合开始后几秒内收不到任何事件时，会自动切到
`GET /v1/events/batch?since=<seq>&timeout=<ms>`：这是一个有界的长轮询 JSON 接口
（`{events, latestSeq}`），能正常穿过隧道。两条通道用事件 `seq` 去重；daemon 重启导致
序号归零时，`latestSeq`/`X-Event-Seq` 会让 App 重置水位后重放。named tunnel、局域网直连
仍然走 SSE。

## 2. 主机准备

### 2.1 安装

```bash
# Node 20+
npm install -g claudroid-bridge

# 写入默认配置（~/.config/claudroid-bridge/config.json）
claudroid-bridge init

# 检查配置、工作目录与 cloudflared
claudroid-bridge doctor
```

开发仓库内：

```bash
cd bridge
npm ci
npm run build
node dist/cli.js start
```

### 2.2 主机上的 Claude

daemon 使用主机自己的 Claude 配置：

- 已执行过 `claude login` 的登录态，或
- 主机环境里的 `ANTHROPIC_API_KEY` / 自定义 Base URL 等。

App 不会读取或转发这些值。`claudeExecutable` 可指定主机上的 `claude` 可执行文件；不填时
由 Agent SDK 使用随包 CLI。

### 2.3 配置

默认路径 `~/.config/claudroid-bridge/config.json`（可用 `CLAUDROID_BRIDGE_HOME` 改根目录，
或用 `--config` 指定文件）：

```json
{
  "bind": "127.0.0.1",
  "port": 8787,
  "roots": ["/home/me", "/srv/projects"],
  "defaultCwd": "/home/me",
  "permissionTimeoutMs": 120000,
  "maxUploadBytes": 104857600,
  "maxConcurrentTurns": 4,
  "allowBypassPermissions": false,
  "tunnel": { "mode": "off" }
}
```

- `roots`：App 可浏览、可执行 Claude Code 的绝对路径白名单。
- `defaultCwd`：手机未指定目录时使用的工作目录，必须落在 `roots` 内。
- `permissionTimeoutMs`：工具确认等待上限；超时、断连一律拒绝。
- `maxConcurrentTurns`：同一设备允许的并行 turn 数，默认 `4`，范围 `1–16`；
  设为 `1` 即恢复旧的单 turn 行为。
- `allowBypassPermissions`：默认 `false`。只有明确信任 App 侧操作时才打开。
- daemon 只绑定 `127.0.0.1`；不要把它直接暴露到公网，公网访问请走隧道。

## 3. 配对

```bash
claudroid-bridge start
```

启动后打印 8 位一次性配对码、主机地址，以及一个二维码。配对码 10 分钟内有效、限速、
使用一次即失效；配对成功后 daemon 会立即轮换并打印新码。二维码内容为
`claudroid://pair?v=1&url=…&code=…&name=…`，只在存在手机可达地址（隧道公网 URL 或
局域网 IP）时打印；只监听 `127.0.0.1` 时请先开隧道或用 `--bind 0.0.0.0`。
**二维码等同配对码，不要截图外传。** 用 `claudroid-bridge pair` 可随时显示有效二维码：
它通过本机管理通道向运行中的 daemon 取码，码已过期（或剩余不足 1 分钟）时会自动轮换，
不需要重启服务；`pair --new` 可强制立即轮换。

手机端：

1. 打开 **设置 → 远程主机 → 添加远程主机**，点 **扫描二维码**，对准主机终端上的二维码。
   App 会校验载荷、自动填入地址和配对码并直接发起配对。
2. 也可以手动填主机地址（`https://…` 隧道 URL、局域网 `http://192.168.1.5:8787`，或
   反向代理地址）与配对码，再点 **开始配对**。
3. 配对成功后手机保存一个 32 字节设备令牌；设置页显示在线状态、主机名与工作目录。

令牌在 Android Keystore 里用 AES-GCM 加密后保存到 `files/hosts/hosts.json`，不会进入
`hostsJson`、日志、备份归档或 Android 系统备份（应用已关闭 `allowBackup`）。
daemon 只保存令牌的 SHA-256 哈希，并支持 `claudroid-bridge devices revoke <id>` 吊销。

## 4. 使用

- **当前主机**：首页输入框上方的胶囊、会话抽屉顶部的主机行都能切换「本机 / 主机名」。
  切换是**整个应用上下文**的切换：会话抽屉、首页「继续上次」和设置页都只显示当前主机的
  内容，新会话也绑定到它；选择会持久化，重启后仍是同一台主机。切回「本机」即恢复手机上
  的会话与设置。会话文件仍保存在手机（按 `hostId` 隔离），主机上直接用 CLI 产生的会话
  不会出现在这个列表里（见 §9）。
- **新会话**：选择当前主机后，再点目录胶囊选主机上的工作目录。绑定在首次发送时写入会话，
  之后不可中途切换。
- **远程模型**：只读使用主机的默认模型；设置页的模型按钮不会影响远程会话。
- **附件**：仍用 `@attachments/<name>` 约定。发送前 Kotlin 把本地附件上传到
  `<remoteCwd>/attachments/<name>`，prompt 不变。
- **权限确认与提问**：主机触发 `canUseTool` 时，聊天页出现确认卡片，可「允许一次 /
  本会话总是允许 / 拒绝」，并显示倒计时。Claude 使用 `AskUserQuestion` 提问时，同一通道
  会显示提问卡片：逐题选择选项、多选、或点「其他」输入自由文本，提交后答案回传给 CLI；
  「跳过」等价于拒绝这次提问。手机断连或超时，主机自动拒绝 / 跳过。每台远程主机可在 App
  设置 → 远程主机 → 这台主机 → 执行里单独选择权限模式（自动 / 每次确认 / 自动改文件 /
  只读规划 / 完全放行），手机的全局模式只作用于本机引擎。「自动」对应 Claude 官方 Auto：
  由主机侧分类器审核，一般操作不再逐条转发；「每次确认」才是每次工具调用都转发到手机。
  新配对主机默认「自动」；完全放行仍需主机 `allowBypassPermissions`。
  回合启动前 App 会用 `/v1/health` 的 `permissionModes` 预检：主机不支持所选模式时直接
  提示升级，不再把 daemon 的 400 文案原样抛给用户。旧版 daemon 不上报该字段（空列表），
  此时不做拦截，仍由 daemon 校验，以免误伤实际可用的模式。
- **文件**：设置 → 远程主机 → 浏览主机文件可查看 roots 下的目录，打开/分享会先下载到本机缓存。
- **主机 Claude 会话**：设置 → 远程主机 → 读取主机 Claude 会话会列出守护进程所在机器
  `~/.claude/projects` 下的 CLI 记录（daemon 只读，不改写这些文件；`GET /v1/claude/sessions`
  与 `GET /v1/claude/sessions/<id>`）。选中一条即导入为远程会话，保留 CLI 会话 id，之后在
  会话列表里继续对话时用 `--resume` 接上同一段上下文。导入的是快照，之后主机 CLI 侧的新
  内容不会自动回流。标题取首条真实用户消息（不是会话编号）；同一次用户提问后的连续
  `assistant` 记录（包括中间穿插的工具结果）会合并成一个 Claude 回合，思考与工具调用
  折叠在同一张卡片里，遇到下一条用户消息才分开。再次导入同一会话会更新原来的本地会话，
  不会在列表里新增副本。
- **重连**：daemon 保留有界事件缓冲；网络恢复后 App 从最后的 `seq` 重放并收敛回合状态，
  重复/交叠的事件按 `seq` 去重。Quick Tunnel 下自动改用长轮询，聊天页顶部仍显示主机离线/
  重连提示。
- **隧道**：主机详情页可开启 / 重启 / 停止隧道并复制公网地址。

同一设备默认最多同时跑 4 个 turn（主机 `maxConcurrentTurns`，范围 1–16）；同一个 CLI
会话不能并发 resume，第二个请求会得到 409。新版 App 不会触发这个 409：会话运行中发送的
消息先在客户端排队，当前 turn 结束后再按顺序 `--resume` 发送，界面会显示「排队中」并在
停止 / 清空时丢弃未发送项。不同会话可以并行，各自按 turn id 接收事件与权限确认；但并行
会话若共用同一工作目录，会同时改动同一批文件，冲突需由使用者自行避免。旧版 App 不带
并发能力字段，仍保持单 turn。备份、终端与工作区切换按「是否有任意 turn 在跑」互斥；本地
引擎仍是单 turn。

## 5. Cloudflare Tunnel

APK **不含** cloudflared：连接器必须运行在主机上，手机里的二进制无法反向连到别人的主机。
主机侧也**无需手动安装**：daemon 首次启用隧道时会从 Cloudflare 官方 GitHub Release 下载
固定版本，按内置 SHA-256 校验后安装到 `~/.config/claudroid-bridge/bin/`，之后复用；
`PATH` 中已有的 cloudflared 会优先使用，`tunnel.cloudflaredPath` 可强制指定。

```bash
# 临时隧道：每次启动生成新的 *.trycloudflare.com 地址
claudroid-bridge start --tunnel quick

# 固定隧道：在 Cloudflare 创建 named tunnel 后填入 token 与域名
claudroid-bridge start --tunnel named \
  --tunnel-token <token> \
  --tunnel-hostname claude.example.com

# 或在配置文件中写:
# "tunnel": { "mode": "named", "token": "<token>", "hostname": "claude.example.com" }
```

也可以从 App 的主机详情页开关隧道。quick 地址会变化，长期使用请配置 named tunnel；
Cloudflare Access 场景下，在主机详情页填写 Access Client ID / Secret，App 会在请求头里带上
`CF-Access-Client-Id` / `CF-Access-Client-Secret`。

daemon 会监督 cloudflared：进程退出按退避重启；如果隧道曾连上、之后日志出现连接中断，
且 2 分钟内没有重新注册，也会主动重启连接器。主机休眠或 WSL 网络切换后，连接器可能
进程还在、但已没有到 Cloudflare 的连接，此时公网地址会一直返回 HTTP 530（错误 1033），
自动重启可以避免这种静默故障持续数小时。

## 6. 安全模型

| 项 | 做法 |
| --- | --- |
| 配对 | 8 位一次性码或等价的二维码，10 分钟 TTL、限速、单次使用 |
| 设备令牌 | 32 字节随机；daemon 只存 SHA-256，常量时间比较；手机端 Keystore 加密 |
| 传输 | daemon 默认只监听 `127.0.0.1`；公网经 Tunnel 或用户自己的反代 |
| 工具确认 | 默认拒绝；SSE 断开或超时即拒绝；`bypassPermissions` 需主机显式允许 |
| 路径 | 所有 `fs` 请求先 `realpath`，必须落在 `roots` 内，拒绝 `..` 与 symlink 逃逸 |
| 大小 | 单文件下载/上传与请求体限长（`maxUploadBytes`） |
| 凭据 | 手机绝不发送本机 API Key / Base URL / extraEnv / 代理；主机凭据只存在主机 |
| 日志 | 不记录 token、配对码、prompt 或 Access secret |

**手机与主机的信任边界**：配对成功等于允许这台手机在 `roots` 内执行 Claude Code 并确认工具
调用。只给自己信任的手机配对；丢失手机时在主机上执行 `devices revoke`。

## 7. systemd 示例

```ini
[Unit]
Description=Claudroid Bridge
After=network-online.target

[Service]
Type=simple
User=me
ExecStart=/usr/bin/claudroid-bridge start
Restart=on-failure
RestartSec=3

[Install]
WantedBy=default.target
```

更省事的方式是使用 [`bridge/deploy/`](../bridge/deploy/)：它为当前用户安装
`claudroid-bridge.service`、独立的外部 quick tunnel 与 npm 自动部署定时器。安装后，
`bridge/src/**` 合并到 `main` 触发的新 npm 版本会在约 5 分钟内自动装到主机并重启 daemon；
隧道在 daemon 之外运行，因此升级不会改变手机保存的公网地址。

```bash
loginctl enable-linger "$USER"
bash bridge/deploy/install.sh
```

## 8. 排障

| 现象 | 处理 |
| --- | --- |
| 配对失败 401 | 配对码已用过或已过期；运行 `claudroid-bridge pair` 自动刷新（或 `pair --new` 强制轮换）；daemon 未运行时才需要先启动/重启服务 |
| 设置页一直离线 | 检查地址能否在手机浏览器打开 `/v1/health`；确认 daemon 在跑、端口/隧道正确 |
| 提示协议版本不兼容 | 升级主机上的 `claudroid-bridge` 到与 App 相同的协议版本（v1） |
| 隧道启动失败 | `claudroid-bridge doctor` 检查 token/域名；cloudflared 缺失时 daemon 会自动下载，失败原因会显示在 App 与日志中 |
| 工具确认总是被拒 | 手机不在线或超过 `permissionTimeoutMs`；确认 App 在前台且事件通道（SSE 或轮询）已连接 |
| 提问卡片提交后 Claude 仍说没收到回答 | 主机 `claudroid-bridge` 还是旧版，会忽略 `answers`；升级主机 daemon 并重启（npm 自动部署约 5 分钟）后重新提问 |
| 提问仍显示「允许一次 / 拒绝」而不是回答卡片 | 手机 App 还是旧版；安装最新 APK 后再回答 |
| 聊天一直停在「准备中…」 | 主机 daemon 过旧（没有 `/v1/events/batch`）；升级主机上的 `claudroid-bridge`。Quick Tunnel 必须靠轮询回退 |
| 目录选择为空 | `defaultCwd` / `paths` 不在 `roots` 内，或主机的 `roots` 配错 |
| 远程会话报“主机没有允许完全放行” | 改用其他权限模式，或在主机配置开启 `allowBypassPermissions` |
| 远程会话报“claudroid-bridge 版本不支持「自动」权限模式” | 主机 daemon 过旧（0.1.7 之前没有 `auto`）；在主机升级并重启：`npm install -g claudroid-bridge`，或临时改用「每次确认」 |
| 开第二个会话提示「该设备已有任务正在执行」 | App 或主机至少一侧是旧版：新版 App 会带 `concurrent` 能力字段，新版 daemon 才会放行多个 turn；两侧都升级后仍受 `maxConcurrentTurns` 限制 |
| 「自动」模式的工具调用被拒，提示 Auto mode 的 safety check 不可用 | 主机 CLI 走网关/自定义端点时，服务端审查跑不了。在主机环境或 `~/.claude/settings.json` 设 `CLAUDE_CODE_AUTO_MODE_SERVER=0`（用内置分类器），或改用「自动改文件 / 每次确认」 |
| 远程 WebFetch 报 “Unable to verify if domain … is safe to fetch”，但主机上直接运行 `claude` 正常 | daemon 由 systemd/launchd 启动时不会继承登录 shell 的 `HTTPS_PROXY`，而 WebFetch 的域名预检要访问 `api.anthropic.com`；交互式 CLI 有代理所以正常。新版 daemon 已通过 SDK flag settings 自动设置 `skipWebFetchPreflight`，升级后重启即可。其他联网工具仍需要代理时，在主机服务里配置 `Environment=HTTPS_PROXY=…`（或 `systemctl --user import-environment`） |

## 9. 当前限制

- 只支持聊天 + 文件；没有远程终端、git 面板或端口转发。
- 同一设备默认最多 4 个 turn 并发（可配）；同一个 CLI 会话不能并行。多台手机共用主机时
  没有全局并发配额。
- 远程模型只读；模型切换在主机侧配置。
- 会话列表按当前主机隔离，记录仍保存在手机；主机 `~/.claude` 里的 CLI 会话可在主机详情页
  手动导入（见 §4），但导入后不再与主机 CLI 双向同步。
- 切换主机不会改变外观、备份等应用级设置；执行相关的设置（权限模式、工作目录、主机文件）
  跟随当前主机。
- npm 安装是当前推荐方式。单文件二进制分发（Node SEA / Bun compile）在真机闭环后继续。
  `bridge-release.yml` 在 `bridge/` 代码变更落到 `main` 后通过 npm trusted publishing
  自动发布（无长期 token、无需人工批准），不影响 App 的自动发版。
- quick tunnel URL 会变化；长期使用请用 named tunnel。
