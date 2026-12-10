# Flutter 前端子系统

**范围**：add-to-app 模块。`compose-rewrite` 分支起应用界面由 Compose 前端承载
（`docs/DESIGN.md`），`flutter/` 仍参与 Gradle 构建；本页只约束仍需维护的 Flutter 侧代码与
Kotlin ↔ Dart 通道。

## 改之前必须知道（不可破坏）

- 只用 `prism_ui`，不 import Material；Flutter 侧视觉以 `docs/DESIGN_FLUTTER.md` 为准
  （应用当前的 Compose 视觉规范是 `docs/DESIGN.md`）。
- Kotlin ↔ Dart 的通道/事件/方法清单以 `docs/BRIDGE_CONTRACT.md` 为准；改协议两侧一起改。
- 流式 UI 自动滚底；用户上翻后不强行拉回；错误提示给下一步操作，不只给报错码。
- 纯逻辑补 `flutter/test/**`；验证：
  `FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh analyze` / `test`。
- `pubspec` 变更先 `FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh pub get`。
- 首次或 `pubspec` 变更后确保 `flutter/.android/Flutter` 已生成；UNC 报错时删
  `flutter_build.d` 重跑（环境问题，不改仓库代码）。

## 入口

- `flutter/lib/ui/`：页面、组件、主题、动效、Markdown。
- `flutter/lib/models/`：会话、模型、主机、配对数据。
- `flutter/lib/bridge/`：Kotlin 通道与事件封装。
- `flutter/lib/main.dart`：应用入口。

## 验证

- `FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh analyze`
- `FLUTTER_PROJECT=$PWD/flutter ~/bot/win-flutter.sh test`
- UI / 安装 / 升级冒烟用 Android VM 的 `android-use`；MuMu 结果按 `LESSONS.md` L15 标注。

## 深文档

- `docs/DESIGN_FLUTTER.md`、`docs/FLUTTER.md`、`docs/BRIDGE_CONTRACT.md`。
