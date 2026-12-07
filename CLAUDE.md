# Claudroid

唯一开发规范：[`AGENTS.md`](AGENTS.md)。动手前先读；改代码前先读 [`LESSONS.md`](LESSONS.md)。
架构：[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) · 循环：[`docs/LOOP.md`](docs/LOOP.md)。

## 环境速查

- WSL2 + Windows 工具链（JDK 17 / SDK / Flutter 3.47.9 在 `C:\dev-toolchain`）。
- Gradle 用 `~/bot/bin/wsl-gradle.sh`；Flutter 用 `FLUTTER_PROJECT=... ~/bot/win-flutter.sh`。
- Android VM：Windows 侧的 MuMu x86_64，WSL 通过 adb 连接（常用 `127.0.0.1:5555`）；
  先 `adb devices -l` 确认。UI/安装冒烟用 `~/project/android-use/bin/android-use`，视觉验收才截图。
- CI：PR 跑 `ci.yml`；push `main` 跑 `release.yml` 发 APK；bridge 单独 npm 发布。

## 红线

- `targetSdk = 28` 不改；删 jail 必须走 `RootExec.deleteJail()`（先 umount）。
- 不手动升版本/tag/Release；不 force push；不提交 `jniLibs/`、APK、keystore、`attachments/`。
- 密钥只放 GitHub Secrets；仓库和日志不出现。
- 验证失败不提交；不删/跳过测试、不改 CI 阈值。
- 默认不自动分派 subagent；用户明确要求才分派。飞书循环的 `~/bot/TICK.md` 是长期授权例外。

## 验证

一律按 `AGENTS.md` §2.3：WSL 用 `~/bot/bin/wsl-gradle.sh`，Flutter 用
`FLUTTER_PROJECT=... ~/bot/win-flutter.sh`，Android VM 用 `android-use`。
commit 标题 `Android：一句话总结`；push `main` 触发 CI 发版。

路由、成本分层、交接、循环、发布细节一律看 `AGENTS.md` 及其链接，不要在本文件重复。
