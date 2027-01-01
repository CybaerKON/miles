# Android 签名与升级（重要）

## 问题根因

此前 CI 每次在全新的 GitHub Actions runner 上跑 `gradle assembleDebug`，用的是 runner 临时生成的 debug keystore：
- 每次构建的签名密钥都不同 → 新 APK 与旧版签名不一致 → Android 拒绝覆盖安装，只能卸载重装，应用内数据随之丢失；
- `versionCode` 写死为常量（1、2）→ 即使签名一致，多构建几次也可能遇到"无法降级"。

## 现在的机制（v0.2.1 起）

1. **永久签名密钥**：`C:/Users/Arno/.workbuddy/miles-signing/miles-release.p12`（PKCS12，别名 `miles`，自签证书 CN=Miles TripBook，有效期至 2056 年，SHA-256 指纹 `64:BA:E9:7D:AB:E1:37:B2:8A:84:AC:E0:BC:32:04:79:BC:02:F3:6E:64:71:E5:36:74:3D:B5:33:DE:BA:AF:BF`）。
   - 仓库是 public，所以**密钥不进仓库**；base64 存 GitHub Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。
   - 本地 `C:/Users/Arno/.workbuddy/miles-signing/` 务必保留备份（密钥丢失后将无法再发布可覆盖安装的升级包）。
2. **CI 构建**：`ci.yml` 的 Android job 先把 keystore 解码到 `android/app/miles-release.p12`，`build.gradle.kts` 的 `debug` buildType 检测到该文件即用 `signingConfigs.stable` 签名；构建后用 `apksigner verify --print-certs` 校验指纹必须等于上面的 SHA-256，否则 CI 失败。
3. **versionCode 单调递增**：`1000 + github.run_number`；versionName 递增（当前 0.2.1）。
4. 从此以后：**新包可直接覆盖安装旧包，数据（Room 数据库 + 行程 media 文件 + SharedPreferences）全部保留**；Room 数据库结构升级走 `TripDB.MIGRATION_1_2` 等迁移。
5. 本地 `.gitignore` 已忽略 `*.p12` / `*.jks`，避免误提交。

## 本次过渡（一次性）

- v0.1.1 和 2026-01-01 的 v0.2.0 都是临时密钥签的，v0.2.1 无法覆盖它们，仍需要**最后一次**卸载重装。
- 重装前先在旧版里导出：**我的 → 导出所选/全部计划**（生成 `.tripbook`），卸载、装 v0.2.1 后再 **我的 → 导入旅行计划** 即可恢复。
- 注意：v0.1.1 及更早版本的导出包不含照片（当时还没实现媒体打包）；v0.2.0 起导出包包含照片/动图/视频。
- 如果数据在 v0.2.0 里：先用 v0.2.0 导出 `.tripbook`（含照片）→ 卸载 → 装 v0.2.1 → 导入。

## 给 CI 换密钥（如需）

```bash
cd android && base64 -w0 ../path/to/new.p12 | gh secret set ANDROID_KEYSTORE_BASE64
```
同时更新 `ci.yml` 中校验的 SHA-256 指纹（`keytool -list -v -keystore new.p12` 查看）。
