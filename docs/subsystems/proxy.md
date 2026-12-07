# 代理子系统（OpenAI 兼容桥）

**范围**：`OpenAiProxy` 在本机 loopback 起 NanoHTTPD，双向翻译 Anthropic Messages ↔
Chat Completions（文本、图片、tool_calls、stream、reasoning）。

## 改之前必须知道（不可破坏）

- Anthropic 兼容：CLI 直接请求用户配置的 Base URL（不要带 `/v1`）。
- `stream` 原样转发；非流式不能强制 `true`。
- 上游 401/403/429/400 映射回 Anthropic 错误语义，不要一律 500。
- 本地/内网端点允许空 Key；不要发送空的 `Authorization: Bearer `。
- 真实 Key 只留在代理进程；CLI 只拿占位 token；日志不记录 Key。
- 协议字段变化必须在 `OpenAiMappingTest` 补纯函数测试；用真实响应样例喂解析函数。

## 入口

- `app/src/main/java/app/claudroid/engine/openai/OpenAiProxy.kt`
- `app/src/main/java/app/claudroid/engine/openai/OpenAiMapping.kt`
- `app/src/main/java/app/claudroid/engine/openai/ModelCatalog.kt`
- 单测：`app/src/test/**/OpenAiMappingTest.kt`

## 验证

- `~/bot/bin/wsl-gradle.sh testDebugUnitTest -Pandroid.newDsl=false`

## 深文档

- `docs/ARCHITECTURE.md` §10；协议坑先看 `LESSONS.md` 索引的「代理/协议」条目。
