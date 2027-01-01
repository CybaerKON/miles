# Miles 万里（codename: tripbook）

多端原生旅行日志：**行程 + 花费 + 热力统计 + 多端同步**。五端全部原生实现（R1），一致性靠共享《数据规范》+ fixtures 测试数据约束。

> 定名 **Miles · 万里**（行万里路；docs/07-brand.md）。技术标识暂为 tripbook / com.tripbook.app，发布前统一评估。

## 决策（2027-01-01 已锁定 → docs/05-decisions-locked.md）
- **D1** Android + Windows 双线并行先行；iOS/macOS 用户新版 Mac 编译（shared-swift + XcodeGen）；鸿蒙最后。
- **D2** 同步 = 用户自带网盘（WebDAV/坚果云、S3 兼容桶、夸克）+ 局域网 P2P，**无自建服务器**。
- **D3** 热力图 Tab = 统一聚合层：消费/足迹/强度/密度 四指标 ×（本周/本月/今年/全部/选年/选月/某计划）范围切换。
- **D4** 应用名候选见 docs/06（Miles·万里 / Fogg·福格 / Yonder·远方 / Relay·驿站 / 云游记 / Polo·波罗），待用户拍板；codename TripBook。

## 目录
| 目录 | 内容 | 状态 |
|---|---|---|
| `android/` | Kotlin + Compose + Room（Gradle 工程） | M0 骨架：3 Tab 壳 + 数据层 + 计划列表 |
| `windows/` | WinUI 3（C#/.NET 8，unpackaged） | M0 骨架：NavigationView 3 页 + 独立目录存储 |
| `shared-swift/` + `ios/` `macos/` | SwiftUI 共享模型 + XcodeGen 工程 | M0：模型/存储 + 两端 App 壳（Mac 上 `xcodegen generate` 构建） |
| `harmony/` | ArkTS（DevEco Studio） | 未开始（最后一批） |
| `specs/` | `.tripbook` 数据规范 v1（各端单一事实源） | v1 定稿中 |
| `fixtures/` | 跨端一致性测试数据 | demo-trip.json |
| `docs/` | 需求 R1-R24 / 架构 / 决策 / 命名 / 热力图 / 各端构建说明 | ✓ |

## 里程碑
- **M0（本次提交）**：需求+决策+规范+三端骨架入库。
- **M1**：CRUD 全通（新建/编辑/删除计划与条目、自动排序、预算加和）+ `.tripbook` 单本导入导出。
- **M2**：热力图聚合层 + 日历强度视图先行，地图类随后。
- **M3**：WebDAV 同步 + 局域网 P2P；个人资料/锁屏/灵动岛分期。

## Git
- 远程仓库：https://github.com/CybaerKON/miles （public，main 分支）
- 全程 Git 管理；编译产物目录已 gitignore（R22）
