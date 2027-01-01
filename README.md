# TripBook（暂名）· 跨端原生旅行日程应用

> 五端原生（Android/iOS/鸿蒙/Windows/macOS）· 数据规范共享 · 局域网同步 · 独有 `.tripbook` 导入导出格式。
> 状态：**M0 规划阶段**——需求与架构文档已完成，等用户确认 D1–D6 决策后动工。

## 文档地图

| 文档 | 内容 |
|---|---|
| [docs/00-requirements.md](docs/00-requirements.md) | 需求梳理 R1–R24（用户语音逐条整理） |
| [docs/01-architecture-proposals.md](docs/01-architecture-proposals.md) | 架构方案与决策清单 D1–D6（含推荐项） |
| [docs/03-heatmap-ideas.md](docs/03-heatmap-ideas.md) | 热力图 Tab 四个候选方案 |
| [specs/data-schema-v1.md](specs/data-schema-v1.md) | 数据规范 v1（JSON Schema/.tripbook 格式/合并规则） |
| [design/](design/) | 设计规范（待建：tokens + 组件清单） |
| [sync-protocol/](sync-protocol/) | 局域网同步协议（待建：mDNS+HTTP+合并） |

## 目录约定

```
android/   Kotlin + Jetpack Compose（app/ 源码；build-artifacts/ 产物，与源分离）
ios/       Swift + SwiftUI（需 Mac 编译）
harmony/   ArkTS + ArkUI（DevEco Studio）
windows/   C# + WinUI 3
macos/     Swift + SwiftUI
fixtures/  跨端一致性测试数据（同一组 JSON，五端跑同一断言）
docs/      需求/架构/决策记录
specs/     数据规范
sync-protocol/ 同步协议规范
```

## 工程纪律

- 全程 Git；每轮修改独立提交。
- 编译产物（build*/、*.apk、*.ipa 等）不入库；产物与源码分离。
- 开源目标 GitHub（GPLv3 或 MIT 待定）；需要凭据时向用户索取。
- 不确定的先问、带方案（用户明确要求）。

## 待用户拍板（阻塞项）

D1 架构=方案 A（纯规范共享）？D2 顺序=Android 先行？D3 同步=局域网 P2P？D5 应用名？iOS/macOS 是否有 Mac？
