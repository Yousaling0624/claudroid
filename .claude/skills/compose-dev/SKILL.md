---
name: compose-dev
description: 新增或修改 Jetpack Compose UI 时使用。用 @Preview 与 Roborazzi/Robolectric 截图自检，避免为看样式反复编译安装 APK；覆盖状态、深浅色、字体缩放与多尺寸，并给出本项目的 Gradle 验证命令与汇报格式。
---

# Compose UI 开发规范

适用 `app/src/main/java/app/claudroid/ui/**`。Flutter 前端（`flutter/`）不在本技能范围，用
`flutter-dev`。与 `AGENTS.md` / `docs/code-standards.md` 冲突时以它们为准。

## 0. 项目事实（先看，别照抄通用模板）

- **截图方案已确定**：`app/build.gradle.kts` 已配置
  `org.robolectric:robolectric:4.18.1` + `io.github.takahirom.roborazzi:roborazzi:1.81.0`
  （均为 `testImplementation`）。**不要再引入 Paparazzi 或其它截图库。**
- **没有 Roborazzi Gradle 插件**，也不存在 `recordPaparazziDebug` / `recordRoborazziDebug`
  任务；现有截图测试在 `@Before` 里设 `roborazzi.test.record=true`，直接
  `captureRoboImage` 到 `app/build/screenshots/`。以
  `app/src/test/java/app/claudroid/ui/gallery/DesignGalleryScreenshotTest.kt` 和
  `PermissionCardsScreenshotTest.kt` 为模板。
- **没有 ktlint / detekt**。项目现有的 UI 检查是
  `python3 tools/check-design-literals.py` 与 Android `lintDebug`。
- **WSL 构建**一律走 `~/bot/bin/wsl-gradle.sh`，并带 `-Pandroid.newDsl=false`（L03/L04）。
- 多预览注解在 Compose 1.13.0 的 `ui-tooling-preview` 中可用：
  `@PreviewLightDark`、`@PreviewFontScale`、`@PreviewScreenSizes`。
- JVM 截图关闭 RenderEffect，玻璃走 fallback；它不能替代真机/系统栏/键盘/性能验证。

## 1. 默认流程：Preview + 截图，不是装 APK

开发和调整 UI 时，**禁止默认走「编译 APK → 安装模拟器/真机 → 查看」**。优先用 `@Preview`
表达状态，用 Roborazzi 生成 PNG 作为 CLI 下的视觉反馈。只有第 5 节列出的情况才构建安装。

## 2. 每个新增 / 修改的 Composable 必须配套 `@Preview`

- 预览函数用 `private`，放在组件文件底部，使用假数据；不依赖网络、数据库、ViewModel、
  `AppContainer`。
- 按组件/页面的实际状态覆盖：**正常、空数据、加载中、错误、超长文本**。没有的状态不硬造，
  但新增了状态就必须有对应预览。
- 用多预览注解覆盖主题、字体与尺寸，可叠加在同一个预览函数上：

```kotlin
@PreviewLightDark      // 浅色 / 深色
@PreviewFontScale      // 字体缩放 0.85–2.0（必须检查 1.0 / 1.5）
@PreviewScreenSizes    // 手机 / 横屏 / 折叠 / 平板 / 桌面
@Composable
private fun FooContentPreview() {
    GlassPreviewHost {
        FooContent(state = FooState.sample(), onAction = {})
    }
}
```

- 状态较多时按状态拆成多个 private 预览函数（如 `FooEmptyPreview`、`FooErrorPreview`），
  不要用一个可变参数模拟所有状态。
- **页面拆成「有状态外层 + 无状态内容层」**：`FooScreen` 负责收集状态、生命周期与回调，
  `FooContent`（或项目现有的 `...Content` 命名）只接收参数和回调。Preview 与截图都对准
  无状态层，这样不需要启动 ViewModel 或引擎。
- 玻璃/材质预览使用项目现有的 `GlassPreviewHost`，不要自己搭主题宿主。
- **不要批量迁移存量 73 个手工 `@Preview`**；本规范约束新增与本次修改的 Composable，
  存量迁移是独立任务。

## 3. AI 自行确认视觉效果（Roborazzi）

1. 修改页面/关键组件时，新增或更新对应的截图测试；组件级状态可由 Preview 覆盖，截图按
   **页面 / 关键组件**粒度落盘，不要求每个叶子组件各写一个测试。
2. 以现有测试为模板：`RobolectricTestRunner` + `@GraphicsMode(NATIVE)` +
   现有 `@Config` 写法（**qualifiers 从现有测试复制，不要猜字符串**）；用
   `GlassPreviewHost(enabled = false, themeMode = ...)` 包住无状态内容层，测量 decor view
   后 `captureRoboImage` 到模块工作目录的 `build/screenshots/<name>.png`
   （即 `app/build/screenshots/`）。
3. 运行单个截图测试：

```bash
~/bot/bin/wsl-gradle.sh testDebugUnitTest -Pandroid.newDsl=false -PskipProot \
  --tests app.claudroid.ui.gallery.DesignGalleryScreenshotTest
```

   新测试把 `--tests` 换成自己的全限定类名。产物在 `app/build/screenshots/`。
4. **用 Read 打开生成的 PNG 实际检查**：溢出、对齐、遮挡、截断、颜色、深浅色表现、
   字体缩放后的换行与按钮高度。发现问题继续改并重新生成，直到符合预期再汇报。
5. 截图测试至少覆盖浅色 / 深色；布局敏感的改动再加小屏（如 320–360dp）与字体缩放 1.5
   的用例。不要只断言文件存在就宣称视觉通过——必须看图。
6. 参考命令（设计系统文档同款）：

```bash
~/bot/bin/wsl-gradle.sh testDebugUnitTest -Pandroid.newDsl=false -PskipProot \
  --tests app.claudroid.ui.chat.PermissionCardsScreenshotTest
```

## 4. 适配性检查

改完至少确认：

- 小屏（≈320–360dp）、常规屏（360×720dp）、平板（≥600dp）
- 字体缩放 1.0 / 1.5
- 浅色 / 深色
- 空数据、加载中、错误、超长文本
- 文本截断/换行、按钮与触控目标没有被挤压或遮挡

Preview 注解负责表达这些组合；截图测试负责把布局敏感的组合落成 PNG。

## 5. 什么时候才构建并安装到模拟器/真机

只有以下情况：

- 涉及系统 API 或权限（相机、定位、通知、蓝牙、后台服务）
- 涉及系统栏、手势导航、键盘/IME、insets 等平台特有表现
- 真机性能与动画流畅度
- 发版前验收

构建前**必须先说明为什么截图测试无法验证该改动**。安装/冒烟用
`~/project/android-use/bin/android-use`；构建仍走 `~/bot/bin/wsl-gradle.sh`。
真机项按 `AGENTS.md` §9 / L15 标注「待真机验证」，MuMu x86_64 绿灯不算 arm64/root 验证。

## 6. 每次修改后的检查顺序

1. 设计字面量：`python3 tools/check-design-literals.py`
   （新 UI 不得新增 `Color(0x…)`、`.dp`、`.sp`、数字圆角；令牌文件与 allowlist 除外。）
2. 相关单测 + 截图测试：
   `~/bot/bin/wsl-gradle.sh testDebugUnitTest -Pandroid.newDsl=false -PskipProot --tests <类名>`
3. 编译确认：`~/bot/bin/wsl-gradle.sh assembleDebug -Pandroid.newDsl=false`
   （仅用于确认编译，不用于看样式；迭代阶段不必每次改动都跑完整 APK。）
4. 需要时跑项目已有 lint：`~/bot/bin/wsl-gradle.sh lintDebug -Pandroid.newDsl=false`。
5. 提交前按 `AGENTS.md` §2.3 跑完整验证：`testDebugUnitTest assembleDebug`。

## 禁止事项

- 禁止为看一个样式改动完整安装 APK。
- 禁止没有 Preview 或截图就声称「UI 已完成」。
- 禁止为通过检查而删除测试、关闭 lint、吞掉异常或跳过测试。
- 禁止顺手重构与当前任务无关的代码。
- 禁止新增 Paparazzi / 其它截图库（项目已选 Roborazzi）。
- 禁止批量迁移存量 Preview 或顺带改无关 UI。

## 完成汇报格式

- 改了什么（文件与要点）
- 用了哪种预览/截图方式，检查了哪些状态、尺寸、主题（附 PNG 路径）
- lint 与测试结果（命令 + 结果；未跑项说明原因）
- 是否需要真机确认，以及原因；真机项明确标「待真机验证」
