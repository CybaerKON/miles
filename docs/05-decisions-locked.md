# 05 · 决策记录（2027-01-01 用户拍板）

## D1 开发顺序 → **Android + Windows 双线并行**（已定）
- 两端均可在当前 Windows 机器上开发/编译（dotnet 9.0.306 ✓；Android 走 Gradle，本机暂无 Gradle→ 先写全代码，构建交 GitHub Actions 或后续本地装 Gradle+SDK）。
- iOS/macOS：用户**有 Mac 和 iOS 设备** → Swift 源码先行（本仓库 `shared-swift/`），XcodeGen 生成工程，用户在 Mac 上编译调试；GitHub Actions 免费 macOS runner 也可做 CI 编译。
- 鸿蒙：需 DevEco Studio，最后一批。

## D2 同步与账号 → **用户自带网盘后端 + 局域网 P2P（无自建服务器）**（已定）
- 项目本身不做服务器（开源软件原则）。
- 用户在"我的→同步"里接入自己的存储：**S3 兼容桶 / WebDAV（坚果云）/ 夸克网盘**（本地已装夸克 CLI 技能可复用其授权经验）。
- 局域网直连同步保留（同账号、同 WiFi 即时互推）。
- "登录"= 本地账号档案（多端填同一 ID 即配对），不引入第三方 OAuth。
- 详见 `sync-protocol/00-sync-design.md`。

## D3 热力图 → **全都要，做统计聚合器 + 视图切换**（已定）
- 底部第二 Tab 是**统计入口**：地图承载 H1 消费 / H2 足迹 / H4 记录密度；日历热力图（H3）作为同 Tab 内的一种视图。
- 顶部两组切换器：**指标**（消费/足迹/强度/密度）× **时间范围**（过去一周/一月/一年/全部/某一年/某一月/某个计划内）。
- 开发顺序不重要，核心是先做**统一聚合层**：输入=全部条目，输出=按指标×范围聚合的数据集，四种视图都吃这一个接口。

## D4 应用名 → 待用户从候选中挑选（codename: TripBook）
见 `docs/06-naming-candidates.md`。代码仓库名/包名暂用 `tripbook` / `com.tripbook.app`，定名后只改显示名与品牌资产。
