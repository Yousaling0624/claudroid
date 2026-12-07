# 发布子系统

**范围**：Gradle / AGP、Flutter add-to-app 构建、CI、签名、release notes。

## 改之前必须知道（不可破坏）

- 不手改版本号 / tag / Release；push `main` 时 `release.yml` 生成
  `versionName = 0.1.<run_number>`、`versionCode = 1000 + run_number`，并创建/更新 GitHub Release。
- 本地 `versionName` 由 `localVersionName()` 推导（无 tag 时 `0.1.0-dev`），只是本地基线。
- PR 只跑 `.github/workflows/ci.yml`（测试 + debug APK）；push `main` 跑 `release.yml`。
- 纯文档改动不命中发版路径；不要为了发版改无关文件。
- 签名密钥只放 GitHub Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、
  `ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`；没有密钥时 CI 用 debug key 签名。
- `bridge/` 单独由 `bridge-release.yml` npm 发布，不进入 App 发版路径。
- 不删除 / 跳过测试，不改 CI 阈值来「通过」。

## 本地构建

```bash
# WSL（项目根目录）
~/bot/bin/wsl-gradle.sh testDebugUnitTest assembleDebug -Pandroid.newDsl=false
# 输出：app/build/outputs/apk/debug/app-debug.apk

# Flutter（Windows 侧）
FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh analyze
FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh test
```

## 入口

- `.github/workflows/ci.yml`、`release.yml`、`bridge-release.yml`
- `.github/scripts/`、`app/build.gradle.kts`、`flutter/pubspec.yaml`
- `docs/FLUTTER.md` §构建；完整验证矩阵见 `AGENTS.md` §2.3。
