# DESIGN.md

> 本文件是 Claudroid Compose 前端的**设计硬规则入口**：颜色、圆角、间距、字体和玻璃参数
> 从哪来、什么时候能用、什么绝对不能写死。详细令牌表与组件清单见
> [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md)，设计语言与历史见
> [`docs/DESIGN.md`](docs/DESIGN.md)。冲突时以本文件的硬规则和 `AGENTS.md` 为准。

## 1. 唯一令牌来源

所有视觉数值必须来自现有 theme，不新建平行的 `DesignTokens.kt`：

| 类别 | 位置 | 入口 |
| --- | --- | --- |
| 颜色 | `ui/theme/ClaudroidTokens.kt` | `ClaudroidTheme.colors` |
| 圆角 | `ui/theme/ClaudroidTokens.kt` | `ClaudroidTheme.shapes`（12 / 20 / 28 / 胶囊） |
| 间距 | `ui/theme/ClaudroidTokens.kt` | `ClaudroidTheme.spacing`（4 / 8 / 12 / 16 / 24 / 32） |
| 固定尺寸 | `ui/theme/ClaudroidTokens.kt` | `ClaudroidTheme.sizes` |
| 字体 | `ui/theme/Theme.kt` | `AppType` / `SettingsType` / `AppTypography` |
| 列表密度 | `ui/theme/ClaudroidTokens.kt` | `LocalUiDensity`（紧凑 / 标准） |
| 玻璃参数 | `ui/glass/GlassTokens.kt` | `glassSurface(style, shape)` 内部读取 |

- 新代码禁止 `Color(0x…)`、`.dp`、`.sp`、`RoundedCornerShape(<数字>)` 字面量。
- `ui/theme/**` 与 `GlassTokens.kt` 是唯一豁免；`tools/design-literals-allowlist.txt`
  只是存量清账单，新文件不得加入。
- 提交前运行：`python3 tools/check-design-literals.py`。

## 2. 颜色规则

- 橙色（`accent`）是**焦点色，不是主题色**：只用于主操作、聚焦边框、品牌标记和少量强调。
  大面积铺橙会破坏暖纸质感。
- 正文用 `textPrimary`；说明/副标题用 `textSecondary`（对比度 ≥ 4.5:1）；时间戳等辅助
  信息才用 `textTertiary`，且不用于需要逐字阅读的说明。
- 错误分两级：设置行/菜单里的破坏性文字用 `danger`；错误提示条用 `alert`
  （浅色 `#E5534B`，深色提亮），配 12% 同色底和同色描边。
- 实色卡片、输入框、菜单的 1dp 描边用 `solidBorder`；玻璃边缘的渐变亮边由
  `glassSurface` 自己绘制，调用方不要再叠一层白色边框。
- 不使用纯黑、蓝灰或 Material 默认灰；深色模式用暖近黑 `#1C1B1A`。

## 3. 玻璃规则

- 统一入口 `Modifier.glassSurface(style, shape)`；三种权重：
  `Chrome`（圆钮/胶囊）、`Panel`（抽屉/大面板/输入栏）、`Popup`（菜单/对话框）。
- 可点击的玻璃按钮（圆钮、胶囊、Primary/Ghost）统一用 `ui/glass/LiquidButton.kt`：
  移植自 Kyant0/AndroidLiquidGlass 的 `LiquidButton`（vibrancy + blur + lens +
  拖动跟随高光），不再在调用方自拼 tint/圆角/按下态；开关统一用
  `ui/glass/LiquidToggle.kt`（同源 `LiquidToggle`，玻璃透镜 + 弹簧拖动）；
  面板与菜单仍走 `glassSurface`。
- 玻璃节点必须是页面内容采样层（`.glassSource(pageGlass)`）的 **sibling**，不能放进被
  采样的内容里，否则会采样到自己。
- 外层普通 `Box` 负责尺寸与偏移，内层只用 `fill` 类修饰符接 `glassSurface`；不得丢掉
  调用方的修饰符链（`GlassSurfaceSizingTest` 守护）。
- 参数集中在 `GlassTokens`：模糊 20–28dp、饱和度 1.30（`colorControls` 的
  `brightness` 中性值是 0，不是 1）、深色白色 tint 6–10%、1dp 渐变描边
  （左上白约 20–26% → 右下 2–3%）、1dp 顶部亮线 + 底部暗边；边缘绘制必须裁剪到圆角形状，
  不能溢出成白线。
- 同屏大面积实时模糊面板 ≤ 3；列表内的玻璃面板必须用 `graphicsLayer` 单独成层。
- 设置页卡片、列表行、错误提示等**阅读型实色表面不用玻璃**：实色 + 1dp `solidBorder`。
- API < 31 或用户关闭玻璃时，`glassSurface` 自动降级为半透明实色 + 1dp 描边，不得崩溃
  或无效果；降级由组件内部处理，调用方不写 `Build.VERSION` 分支。

## 4. 字体与密度

- 聊天/通用文案用 `AppType`；设置页专用 `SettingsType`（行标题 17sp、副标题 13sp）。
- 列表行距与字号随 `LocalUiDensity` 缩放；紧凑模式只缩小尺寸，不改变字重与字族。
- 新增列表必须读取 `LocalUiDensity`，不要另写 `if (compact)` 魔法数。
