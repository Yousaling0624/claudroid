# Claudroid

完整开发规范在仓库根目录 [`AGENTS.md`](../AGENTS.md)；先看顶部「入口路由」，
改代码前看 [`LESSONS.md`](../LESSONS.md) 索引与相关条目，不要整篇通读。

最低限度必须遵守：

- 主要改 `app/`；`flutter/` 是应用唯一的前端（Gradle 构建必需），改它需另跑
  `FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh analyze` / `test`。
- 不要提交 `app/src/main/jniLibs/`、APK、keystore。
- 改完跑 `~/bot/bin/wsl-gradle.sh testDebugUnitTest assembleDebug -Pandroid.newDsl=false`
  （WSL 不要直接 `./gradlew`；CI 用 `./gradlew`）。
- Android VM（MuMu）冒烟用 `~/project/android-use/bin/android-use`；真机项标「待真机验证」。
- `targetSdk = 28` 是 PRoot 能执行的前提，不要随手升。
- 不要手动升版本号、打 tag、发 Release；CI 自动生成 `v0.1.<run_number>`。
- 不要提交或打印 API Key、签名密码。
- commit 标题使用 `Android：一句话总结`，正文用列表写具体改动。
- 不要自动启动 subagent：只有用户在当次需求里明确要求分派时才用，否则直接实现。
