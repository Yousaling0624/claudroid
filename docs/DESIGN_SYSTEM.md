# Claudroid 设计系统（Compose）

> 新增界面、改视觉或评审 UI 前先读本文。它是 `app/src/main/java/app/claudroid/ui/` 的
> 操作手册；设计语言的来龙去脉见 [`DESIGN.md`](DESIGN.md)，Flutter 模块的历史规范见
> [`DESIGN_FLUTTER.md`](DESIGN_FLUTTER.md)。

设计语言是**暖纸色 + 陶土橙**：平面纸张、1dp 发丝描边、衬线体承载助手的声音。
橙色是焦点色，不是主题色：只出现在用户要点的动作、聚焦边框和少量品牌标记上。

## 1. 三层结构

1. **令牌层** — `ui/theme/ClaudroidTokens.kt`、`Theme.kt`
   - `ClaudroidTheme.colors`：语义颜色角色。
   - `ClaudroidTheme.spacing`：4 / 8 / 12 / 16 / 24 / 32 节奏。
   - `ClaudroidTheme.shapes`：12 / 20 / 28 / 胶囊四级圆角。
   - `ClaudroidTheme.sizes`：顶栏、抽屉、输入框、设置页等固定组件尺寸。
   - `SettingsType`：设置页专用字号/字重；`AppType` 服务聊天与通用文案。
   - 旧词汇 `MaterialTheme.appColors`、`Radii`、`Spacing` 只服务尚未迁移的文件；新代码
     不得再新增旧词汇用法。
2. **玻璃分层** — `ui/glass/GlassSurface.kt`、`ui/glass/PageGlass.kt`
   - 根 `rememberLayerBackdrop()` 在 `MainActivity` 提供；每个页面用
     `rememberPageGlass()` 建立自己的采样层。
   - 页面内容节点：`.glassSource(pageGlass).claudroidBackground()`；chrome / 弹层是它的
     **sibling**，不能放进被采样的内容里。
   - `Modifier.glassSurface(style, shape)` 是唯一玻璃入口；`Chrome`（圆钮/胶囊）、
     `Panel`（抽屉/大面板）、`Popup`（菜单/对话框）。
3. **公共组件层** — `ui/settings/components/`、`ui/components/`、`ui/glass/`
   - 设置页公共组件：`SettingsScaffold`、`SettingsSection`、`SettingsCard`、`SettingsItem`、
     `SettingsInput`、`SettingsDropdown`、`SettingsNote`（均在 `ui/settings/components/`）。
   - 全局 chrome：`FloatingTopBar`、`ClaudeComposer`、`AppDrawer`（`SessionDrawer.kt`）、
     `AnchoredPickerPanel`（主机/目录选择）。
   - `GlassPreviewHost`：预览与截图用的采样宿主，默认固定 360×520；浅/深色用
     `@Preview(uiMode = ...)` 声明。

## 2. 令牌速查

### 颜色（`ClaudroidTheme.colors`）

| 角色 | 用途 |
| --- | --- |
| `background` | 页面底色（暖纸） |
| `surface` | 卡片、输入框、抽屉面 |
| `surfaceRaised` | 选中行、用户气泡、次级填充 |
| `glassTint` / `glassBorder` / `glassHighlight` | 玻璃体色、1dp 边、顶部高光 |
| `solidBorder` | 实色卡片 / 字段 / 缩略图的 1dp 发丝边（深色为 `glassBorder` 14%，避免白框；玻璃仍用 `glassBorder`） |
| `textPrimary` / `textSecondary` / `textTertiary` | 主/次/三级文字 |
| `accent` / `accentSoft` / `onAccent` | 焦点、发送/停止、品牌标记；`accentSoft` 只做小面积底 |
| `danger` / `success` | 错误、危险动作 / 在线状态点（success 不用于正文） |
| `shadow` | 阴影与深色玻璃内阴影 |
| `backgroundGradientTop` / `backgroundGradientBottom` | 页面暖色渐变的两端 |

正文链接、裸 URL、来源标题用 `MaterialTheme.appColors.accentInk`（文本安全的陶土色）；
橙色 `accent` 只做填充、描边、图标，不用来写长文本。一屏橙色填充面积 < 5%。

### 圆角（`ClaudroidTheme.shapes`）

`small` = 小标签 / chip / 图标块；`medium` = 按钮 / 卡片 / 菜单；`large` = 弹层 / 抽屉；
`fullShape` = 圆钮 / 胶囊。需要新档位时先改 `ClaudroidShapes`，不在页面里写数字。

### 间距（`ClaudroidTheme.spacing`）

`xxs 4` / `xs 8` / `sm 12` / `md 16` / `lg 24` / `xl 32`。页面左右边距用
`sizes.settingsPageHorizontal`；组件内边距优先取 spacing，组件自身尺寸取 sizes。

### 字体（`SettingsType` / `AppType`）

设置页 H1 `h1`、分区标题 `h2`、眉题 `eyebrow`、说明 `intro`、行标题 `rowTitle`、
字段标签 `fieldLabel`、辅助文案 `rowSubtitle`、当前值 `value`、根页 hero `hero`。
聊天正文用 `AppType.assistantBody`，UI 标签用 `AppType.caption` / `menuItem`。

## 3. 玻璃分层（真实事故规则）

`glassSurface` 必须把材质**追加在调用方的修饰符链之后**，不能丢弃链上的 `size` / `offset` /
`onSizeChanged`。2026-12 之前它曾整条丢链：写在 `glassSurface` 前面的 `width(...)` 失效，
下拉菜单在真机上塌到屏幕顶部、`menuSize` 恒为 0；胶囊和圆形按钮也缩成文字大小
（`GlassSurfaceSizingTest` 守护）。因此几何一律交给外层：

```kotlin
// ✅ 外层普通 Box 管几何，内层只 fill，再上材质
Box(Modifier.offset { ... }.width(menuWidth).heightIn(max = menuMax)) {
    Column(
        Modifier
            .fillMaxWidth()
            .glassSurface(GlassSurfaceStyle.Popup, ClaudroidTheme.shapes.mediumShape)
    ) { ... }
}

// ❌ 几何写进玻璃内层：锚定与测量没有独立的外层节点可挂
Column(Modifier.width(menuWidth).glassSurface(...)) { ... }
```

其他玻璃规则：

- 玻璃只用于 **chrome / 弹层 / 返回钮**：顶栏胶囊、输入栏、抽屉面、菜单、对话框、
  设置返回键。卡片与设置行必须是实色 `surface` + 1dp 边框，不用玻璃。
- 页面内容必须有一个且只有一个 `verticalScroll`，由 `SettingsScaffold` 或页面 scaffold
  拥有；卡片内部、下拉菜单内部不要再套页面级滚动。
- 顶部栏和 Composer 是页面采样层的 sibling；不要放进 `.glassSource(...)` 的内容里。
- API < 31 或关闭玻璃时，`glassSurface` 自动退化为半透明实色 + 同款描边；不要另写 fallback。

## 4. 公共组件

- **`SettingsScaffold`**：页面骨架。负责一个滚动列、H1/intro、悬浮玻璃返回键、下拉菜单
  宿主和页面采样层。新设置页必须用它，不要自己搭 `Column` + `verticalScroll`。
- **`SettingsSection`**：卡片外的眉题 + 可选说明 + 内容；页面按「短主题列表」组织。
- **`SettingsCard`**：实色纸卡，自动在**直接子节点**之间画发丝分隔线。不要把整段内容
  包进一个 `Column` 再塞进来，否则卡片只看到 1 个子节点、没有分隔线。
- **`SettingsItem`**：一行设置。左侧图标块、标题/副标题、右侧 `trailing` / `value` /
  chevron 三选一；`selected` 会把行语义设成 RadioButton。
- **`SettingsInput`**：带标签、边框、helper/error 的输入壳；聚焦边框用 `accent`。
- **`SettingsDropdown`**：锚定下拉。菜单由 `SettingsScaffold` 的宿主以同窗口 Popup 玻璃
  渲染，空间不足自动上翻；不要改用 `DropdownMenu` / `Popup` 自己搭。
- **`SettingsNote`**：卡片内/行内反馈，`Neutral` / `Success` / `Danger` 三种语气。
- **`FloatingTopBar`**：四个分离的玻璃胶囊；标题菜单和模型菜单由调用方以 slot 传入。
- **`ClaudeComposer`**：输入 + 附件 + 发送/停止的一整块 Panel 玻璃；`mediumShape`
  而不是胶囊，保证多行时 40dp 按钮不被圆角裁掉。
- **`AppDrawer`**：会话抽屉；顶部/底部 chrome 是玻璃，历史行是实色。
- **`AnchoredPickerPanel`**：主机/目录选择面板，锚定触发点并在空间不足时上翻。
- **设计画廊**：设置 → 关于 → 开发 →「设计画廊」。`BuildConfig.DEBUG` 才显示，release 构建
  传 null、入口不存在；分组展示颜色、圆角、间距、设置组件、三种玻璃、顶栏/Composer 静态样例。
  改视觉后先看它。

## 5. 硬规则清单

- [ ] Composable 内不得出现 `Color(0x…)`、`.dp`、`.sp`、`RoundedCornerShape(<数字>)`；
      只能用 `ClaudroidTheme` 令牌。`ui/theme/**` 与 `ui/glass/GlassTokens.kt` 是定义处。
- [ ] 玻璃节点外层用普通 `Box` 管尺寸/偏移；内层只用 `fill` 类修饰符再接 `glassSurface`。
- [ ] 玻璃只用于 chrome / 弹层 / 返回钮；卡片与行实色。
- [ ] 滚动只由页面 scaffold 拥有；嵌套列表不要抢垂直滚动。
- [ ] 分隔线由 `SettingsCard` 统一画；行组件不自己画线。
- [ ] 下拉一律 `SettingsDropdown`（锚定 + 空间不足上翻），不手写 Popup。
- [ ] 颜色只走语义角色；橙色只做焦点/填充，正文链接用 `accentInk`。
- [ ] 新增文案与现有中文风格一致；错误提示给出下一步操作，不只给错误码。
- [ ] 新页面有浅/深两个 `@Preview`，用 `GlassPreviewHost` + 样例数据。
- [ ] 提交前跑 `python3 tools/check-design-literals.py`。

## 6. 如何加一个新设置页

1. **路由**：在 `SettingsDestination` 加枚举值；在 `SettingsScreen.kt` 的 `RootEntries`
   加一行，并补 `destinationTitle` / `destinationIcon` / `destinationSummary`；把枚举值
   加入 `ImplementedDestinations`（否则会安全回退到根页）。
2. **页面**：新建 `ui/settings/<name>/<Name>Page.kt`，页面体用
   `SettingsScaffold(title, subtitle, onBack, scrollState) { SettingsSection(...) { SettingsCard { ... } } }`；
   表单用 `SettingsInput` / `SettingsDropdown`，行用 `SettingsItem`，反馈用 `SettingsNote`。
   异步状态留在 `SettingsScreen` 顶层，页面保持无状态、可预览。
3. **预览**：在同一文件底部加浅色/深色两个 `@Preview`（360×520），用 `GlassPreviewHost`
   包住并喂样例数据；然后跑扫描器、单测、`assembleDebug`。

## 7. 已知例外与 burn-down

扫描器的固定豁免：

- `app/src/main/java/app/claudroid/ui/theme/**`（令牌定义）。
- `app/src/main/java/app/claudroid/ui/glass/GlassTokens.kt`（玻璃材质强度，不是布局值）。

`tools/design-literals-allowlist.txt` 只放尚未迁移的存量文件（2026-12-13 共 15 个，随迁移减少）：
`ui/chat/ChatScreen.kt`、`ui/components/` 下的 Brand、ClaudeControls、Glass、GlassSelect、
ModelSheets、Motion、OrganicHalo、PressFeedback、SettingsChrome、SlashPalette，以及
`ui/glass/GlassPreviews.kt`、`ui/md/Markdown.kt`、`ui/workspace/WorkspaceScreen.kt`、
`ui/workspace/WorkspaceTerminal.kt`。
迁移一个就从清单删一个；**新文件与已迁移的首页 / 抽屉 / 设置 / 远程主机 / 备份不得加入**。

## 8. 验证与截图

- 字面量：`python3 tools/check-design-literals.py`
- 单测与构建：`~/bot/bin/wsl-gradle.sh testDebugUnitTest assembleDebug -Pandroid.newDsl=false`
- JVM 截图（浅/深）：`./gradlew testDebugUnitTest -Pandroid.newDsl=false -PskipProot --tests app.claudroid.ui.gallery.DesignGalleryScreenshotTest`
  （Robolectric 4.18.1 + Roborazzi 1.81.0，仅 `testImplementation`；按 360×720dp 渲染，
  产物在 `app/build/screenshots/`，覆盖设置首页、远程主机、设计画廊各浅/深一张。JVM 截图不替代真机，
  且关闭 RenderEffect，玻璃走 fallback 材质。）
- 手动视觉验收：`~/project/android-use/bin/android-use shot --annotate --path /tmp/ui.png`；
  浅色/深色各看设置首页、远程主机、设计画廊三张。
- 设计改动的大原则：先对照本文件与现有截图，再动代码；改完至少看 2–3 张关键截图。
