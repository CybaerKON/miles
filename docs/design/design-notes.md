# 设计笔记（M1 视觉基线 · 来源与规范）

> 用户反馈驱动（2027-01-01）：去 AI 味、用真实原生观感、零 emoji、图文混排必须可见、设置二级化。

## 一、参考（GitHub 实查，2027-01-01）

| 项目 | 借鉴点 |
|---|---|
| **AdventureLog-Client**（DesarrolloAntonio，GPL-3.0 KMP 客户端） | 同品类标杆： trips 内 day-by-day itinerary、places 带 photos/notes/links/dates、按日历与地图视图组织——结构与信息密度直接对标；Android 端 Material 3 Expressive |
| **Google Now in Android**（官方范式仓库） | M3 token 化（colorScheme/typography/spacing 全走 MaterialTheme，零硬编码）、feature 模块化、state hoisting |
| **Trip-Planner**（Kingsley-EZE） | Compose+M3 旅行计划的 MVVM/Clean 架构印证 |
| Material 3 官方规范 / Fluent 2（Windows） | 各端组件形态的最终依据（草图即按此观感绘制） |

## 二、去 AI 味清单（对 v1 的修正）
1. 零 emoji——图标一律线稿（见 §三）。
2. 去装饰性渐变与米色暖底；背景中性 `#FAFAF8`，表面白，M3 tonal surface + 1px 弱阴影。
3. 圆角收敛：卡片 12dp、图标容器 8dp、按钮 pill 只用于筛选 chips。
4. 信息密度对齐真实应用：顶栏 44dp、列表行两行制、金额 tabular-nums 右对齐。
5. 封面/照片用插画或真实照片，不用色块渐变假装。

## 三、图标策略（R-用户约定）
- 草图：自绘 1.7px stroke 图标（24×24，round cap/join），几何手绘、风格同类 Lucide（ISC 许可）。
- 实现期：Android 用 **Material Symbols**（Apache-2.0，已在依赖 `material-icons-extended`）；Windows 用 **Fluent 图形**（随 WinUI）；iOS/macOS 用 **SF Symbols**（系统内建）。多端各用自家系统图标=真原生，形状语义跨端一致。

## 四、Design Tokens v1
```
primary        #0B6B8A   onPrimary #FFFFFF  primaryContainer #E1EFF4
tertiary(金额) #A63D2A   success #31705A
background     #FAFAF8   surface #FFFFFF  surfaceVariant #F1F0EC
outline        #E4E2DC   ink #1C1B18  ink2 #57544D  muted #8A867C
typography     系统默认栈；display 20/600 · title 16/600 · body 13/400 · label 11/500
shapes         card 12dp · iconbox 8dp · chip pill
spacing        4dp 基：页边 12 · 卡内 14 · 行距 10/4
elevation      卡片 0 1 2px；顶栏/底栏平（border 分隔）
```
暗色主题（跟随系统）：bg #141414 / surface #1C1C1A / primary #8ACDE8 / 金额 #FFB59B——各端用系统动态色优先（Android 12+ dynamicColor、iOS/macOS 系统材质、Windows Mica）。

## 五、组件 → 原生映射
| 组件 | Android | iOS/macOS | Windows |
|---|---|---|---|
| 底/侧导航 | NavigationBar | TabView / NavigationSplitView | NavigationView |
| 列表卡片 | ElevatedCard | List + InsetGrouped | ListView + Expander |
| 逐日 chips | FilterChip row | horizontal ScrollView + Capsule | RadioButtons/Chips |
| 日历高亮 | 自绘 Compose | 自绘 SwiftUI Grid | CalendarView 变体 |
| 图文混排备注 | Compose Column of blocks | VStack blocks | ItemsRepeater |
| 开关/下拉 | Switch / ExposedDropdown | Toggle / Menu | ToggleSwitch / ComboBox |
| 灵动岛/实况窗 | Live Updates(16+)→厂商通道分期 | ActivityKit Live Activity | —（桌面无） |
