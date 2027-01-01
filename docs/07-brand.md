# 07 · 品牌（2027-01-01 用户拍板）

## 定名
- **英文：Miles**　**中文：万里**
- 出处：「读万卷书，行**万里**路」；Miles = 英文原生距离单位，中英语义严丝合缝。
- 图标方向：里程碑石碑（Milestone）× 行程卡片；正式图标与商店素材在 M1 交付。
- 灵鸟补充：局域网发现协议名保留 `marco/polo` 彩蛋可用（与命名解耦）。

## 技术标识（不动）
- 仓库目录/远程仓库名：`tripbook`（改远程仓库名只影响 URL，开源前可换 miles）
- Android 包名：`com.tripbook.app`；iOS/macOS bundle id：`com.tripbook.*`
- **发布前**一次性评估是否统一改为 `com.miles.app`——现在两套都便宜，发布后不可改。

## 各端显示名
- Android `application:label` = `Miles 万里`
- Windows Window.Title = `Miles 万里`
- iOS/macOS：App 显示名 = Miles（InfoPlist CFBundleDisplayName 由 XcodeGen/InfoPlist 配置，M1 落）
