# 灵动岛 / 实况通知适配（v0.2.2）

调研来源（GitHub 公开项目与厂商文档，2026-01 核验）：
- `lingion/sleepy`：`VendorLiveNotificationAdapters.kt` / `VendorLiveCardRenderer.kt` / `VendorLiveCardSupport.kt`（多厂商实况通知适配最完整参考：Android 16 Live Updates 为主，vivo/魅族/三星 extras 增强）
- `appsfolder/livebridge`：普通通知 → Live Updates 桥接
- `D4vidDf/HyperIsland-ToolKit`、`1812z/HyperIsland`、`HegeKen/AutoRunner/docs/xiaomi-super-island`（小米超级岛 `miui.focus.param` 字段规范与实机 payload）
- `Venompool888/FluidCapsule/docs/COLOROS.md`（ColorOS 流体云走 Android 16 promoted ongoing 的实机笔记）
- 官方：Android Live Updates、小米超级岛开发指南 pId=2131、vivo 原子通知 doc 896、华为实况窗 `notification.live.*`、OPPO/荣耀开发者文档

## 一、为什么之前看不到

1. **只在“今天有日程且正在进行/下一项”时才发通知**：行程日期不在今天（例如示例行程已结束）→ 根本没有通知，状态栏什么都没有。
2. **渠道建成了 `IMPORTANCE_LOW` + `setSilent` + 旧渠道 id**：部分厂商不会把低重要性通知提升为岛/胶囊。
3. **没有接 Android 16 Live Updates 标准**：缺 `POST_PROMOTED_NOTIFICATIONS` 权限、`setRequestPromotedOngoing(true)`、`ProgressStyle`、`setShortCriticalText`，系统不认为是实况通知。
4. **没有厂商扩展 extras**；通知也不随时间刷新。

## 二、v0.2.2 的实现

文件：`android/app/src/main/java/com/tripbook/app/data/Notifier.kt`

- **标准主路径（Android 16 / API 36+）**：`NotificationCompat.ProgressStyle` + `setProgress` + `setRequestPromotedOngoing(true)` + `setShortCriticalText(≤7字)` + `setOngoing(true)` + `POST_PROMOTED_NOTIFICATIONS` 权限；渠道 `miles_live_v3`（vivo 机型 `IMPORTANCE_HIGH`，其余 `IMPORTANCE_DEFAULT`，无声无震动；启动时自动删除旧的 `miles_live` / `miles_live_v2` 渠道以重置重要性）。
  - 覆盖：Pixel、ColorOS 16+（OPPO/一加/realme 流体云）、HyperOS 3+（小米超级岛）、MagicOS 10+（荣耀灵动胶囊）、One UI 8+（三星 Now Bar）等所有支持 Live Updates 的 Android 16+ 机型，**不需要厂商白名单**。
- **厂商增强（API < 36 时附加；API 36+ 保持通知纯净，避免小米把通知降级成普通卡片）**：
  - 小米 / Redmi / POCO：`miui.focus.param`（`param_v2`，`filterWhenNoPermission:false` 保证无权限时回退普通通知；`baseInfo`/`param_island.bigIslandArea.textInfo`/`smallIslandArea`）。
  - vivo / iQOO：`notification.superx.*`（template 2 + capsule + island，反射调用 `setSuperXInfosSceneList` 登记场景；`showNotify=true` 失败回退普通通知）。
  - 三星：`android.ongoingActivityNoti.*`（检测 `com.samsung.feature.nowbar` 后附加）。
  - 荣耀 / OPPO / 华为（旧系统）：无公开三方协议或需商务/AGC 白名单（荣耀意图共享、OPPO UPK SeedlingCard、华为 `notification.live.*` 需 AGC 权益，HarmonyOS NEXT 是 ArkTS Live View Kit），未接入，走普通常驻通知，Android 16+ 时由 Live Updates 自动上岛。
- **通知内容选择**（`pickCard`）：
  1. 今天正在进行的日程（进度条按起止时间计算百分比）→「正在进行：地点」
  2. 今天下一项 →「下一项：地点」
  3. 未来最近一项（含日期）→「下一项：地点」
  4. 今天位于某个行程日期范围内但当天无日程 →「旅行中：行程名 · 第 N 天 / 共 M 天」
  5. 都没有 → 不发（设置页可手动预览）
- **刷新**：App 在前台时每 30 秒重算一次当前/下一项并重发（`onlyAlertOnce`、静默）；数据或开关变化立即刷新。
- **设置 → 实时活动**新增：
  - 「预览实况通知（测试）」：立即发送一条“正在进行：丽江古城 · 木府”的示例卡片（3 分钟内不被自动同步覆盖），用于快速确认状态栏/岛/锁屏是否显示。
  - 「实况通知诊断」：显示厂商/机型、Android 版本、通知权限、系统通知总开关、渠道重要性、Android 16 实时更新支持与 `canPostPromotedNotifications`、小米焦点协议与 `canShowFocus`、vivo 场景登记结果、已附加的厂商扩展；并可跳转系统通知设置 / `android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS`（ColorOS 16 流体云授权页）。

## 三、现实限制（需知悉）

- 第三方侧载 APK 在**未获厂商白名单**时：小米超级岛（需在小米开放平台开通服务/设备白名单）、vivo 原子岛（白名单）、OPPO/荣耀旧系统的私有通道都无法保证上岛；这是系统侧限制，无法通过客户端代码绕过（LSPosed/root 方案不适合普通用户）。
- 能“免白名单”生效的是 **Android 16+ 的 Live Updates 标准通道**。若手机系统低于 Android 16 且非白名单应用，只能显示普通常驻通知（通知栏/锁屏常驻、优先显示）。
- 后台不常驻定时更新：跨条目切换需要 App 在前台（或重新打开）时刷新；后续可加 WorkManager/Alarm 定时刷新（会增加耗电与复杂度）。
- 若诊断页显示 `Android 16+ 实时更新：不支持`，且手机是 OPPO / vivo / 荣耀 / 华为旧系统，请把机型与系统版本发我，可针对该厂商走商务白名单/特定接入方案。
