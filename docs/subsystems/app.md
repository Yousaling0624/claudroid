# App（Kotlin）子系统

**范围**：Android 客户端的数据层、会话逻辑、平台通道、备份、远程主机管理；不含引擎与 OpenAI 代理。

## 改之前必须知道（不可破坏）

- 会话 JSON 读取失败不能让列表崩掉；打开会话时修复崩溃遗留的 `streaming` / `running` 状态。
- 运行中仍可发送：`ChatController.pending` 按 FIFO 保存，当前 turn 结束后串行发送；
  停止 / 清空会话必须同时丢弃排队项，不能让它们在下一次运行时“复活”。
- 设置持久化 key 修改必须向后兼容（如 `root_enabled` → `engine_mode`），读取失败安全回退。
- Kotlin ↔ Dart 的方法/事件以 `docs/BRIDGE_CONTRACT.md` 为准；改协议两侧一起改。
- 备份/恢复格式与合并规则以 `docs/BACKUP.md` 为准。
- 远程主机：设备令牌用 Android Keystore 加密后存 `filesDir/hosts/hosts.json`；
  远程会话只使用主机自己的 Claude 登录 / API Key / Base URL / 模型配置。
- 纯逻辑（解析、路径/参数拼装、设置迁移）必须补 `app/src/test/**` 单测。

## 入口

- `app/src/main/java/app/claudroid/data/`：`AppSettings`、`SessionStore`、`SettingsRepository`、模型。
- `app/src/main/java/app/claudroid/chat/`：`ChatController`、`TurnRepair`、工具展示。
- `app/src/main/java/app/claudroid/bridge/`：`BridgePlugin`、JSON/wire 适配。
- `app/src/main/java/app/claudroid/backup/`、`remote/`、`core/`：备份、远程主机、路径与工作区。

## 验证

- `~/bot/bin/wsl-gradle.sh testDebugUnitTest assembleDebug -Pandroid.newDsl=false`

## 深文档

- `docs/BRIDGE_CONTRACT.md`、`docs/BACKUP.md`；相关教训看 `LESSONS.md` 索引。
