# 子系统路由

> 改某个子系统前先读对应薄页；薄页只放边界、硬约束和入口，细节在链接的深文档里。
> 不知道读哪份时，看 `AGENTS.md` 顶部「入口路由」。

| 子系统 | 什么时候读 | 薄页 | 深文档 |
| --- | --- | --- | --- |
| 引擎 | PRoot / chroot / jail / CLI 进程 / stream-json / 安装升级 | [engine.md](engine.md) | `ARCHITECTURE.md` §2–9、§11 |
| 代理 | Anthropic / OpenAI 协议、流式、tool_calls、reasoning | [proxy.md](proxy.md) | `ARCHITECTURE.md` §10 |
| App | Kotlin 数据层、会话、平台通道、备份、远程主机 | [app.md](app.md) | `BRIDGE_CONTRACT.md`、`BACKUP.md` |
| Flutter | 聊天 / 首页 / 设置 / 抽屉 / 工作区、主题与动效 | [flutter.md](flutter.md) | `DESIGN_FLUTTER.md`、`FLUTTER.md`、`BRIDGE_CONTRACT.md` |
| Bridge | 主机侧 daemon、配对、远程会话、隧道 | [bridge.md](bridge.md) | `REMOTE_HOST.md`、`BRIDGE_CONTRACT.md` |
| 发布 | Gradle / AGP、CI、签名、release notes | [release.md](release.md) | `AGENTS.md` §3、`.github/workflows/` |

规则：

- 薄页不复制深文档内容；发现不一致时以深文档和代码为准，并回来修薄页。
- 改代码前仍要看 `LESSONS.md` 索引里对应领域的条目。
