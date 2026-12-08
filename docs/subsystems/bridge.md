# Bridge / 远程主机子系统

**范围**：主机侧 `claudroid-bridge`（TypeScript / Node 20+）、配对、远程会话、文件 RPC、
Cloudflare 隧道与 systemd 部署。

## 改之前必须知道（不可破坏）

- daemon 默认只绑定 `127.0.0.1`；文件 RPC 路径必须 `realpath` 后复查在 `roots` 内；
  权限默认拒绝、超时/断连即拒绝。
- token、配对码、prompt 不写日志；token 只在不存在时生成，启动失败路径不得改写已有 token（L11）。
- 远程会话只使用主机自己的 Claude 登录 / API Key / Base URL / 模型配置；
  手机不得发送本机 Key、`extraEnv` 或代理设置。
- `bridge/` 单独测试与 npm 分发，不进入 App 发版路径。

## 入口

- `bridge/src/server.ts`、`auth.ts`、`pairing.ts`、`turns.ts`、`files.ts`、`permissions.ts`、
  `runner.ts`、`tunnel.ts`、`cloudflared.ts`、`claude-sessions.ts`。
- 单测：`bridge/test/**`（vitest）。
- 部署：`bridge/deploy/`。

## 验证

```bash
cd bridge && npm ci && npm test && npm run build
```

## 深文档

- `docs/REMOTE_HOST.md`、`docs/BRIDGE_CONTRACT.md`；相关教训看 `LESSONS.md` L11。
