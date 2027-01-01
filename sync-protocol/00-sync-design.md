# 同步设计 v2（D2 已定：用户自带网盘 + 局域网 P2P，无自建服务器）

## 原则
1. 项目零服务器。同步 = 把 `.tripbook` 变更集推到**用户自己的存储**，或局域网设备直连。
2. 每次旅程一个独立文件（R6）→ 同步单元天然是 `trips/<uuid>.json` + 其 media 目录，冲突域最小。
3. 合并策略：字段级 last-write-wins（`updated_at`），删除走墓碑（schema v1 §6）。

## 后端抽象（每端实现同一接口）
```
interface SyncBackend {
  list(prefix): [RemoteFile]          // name, etag/mtime, size
  get(key): bytes
  put(key, bytes, ifMatchEtag?)       // 乐观锁，冲突→合并后重试
  delete(key)
}
```
### 首发三个适配器（优先级排序）
1. **WebDAV**（坚果云原生支持，也是自建 Nextcloud 通用协议）——实现最简单，先做。
2. **S3 兼容桶**（AWS S3 / Cloudflare R2 / 阿里 OSS / 腾讯 COS 均兼容）——用户自填 endpoint+key。
3. **夸克网盘**——走官方开放能力（本地已有 quarkclouddrive skill 的授权与 CLI 经验可复用参考），限量流控按网盘规则。

### 远端目录布局
```
TripBook/
  sync-manifest.json          // 设备注册表 + 各 trip 的 base_version
  trips/<uuid>.json
  media/<item-uuid>/<sha256>.<ext>
  tombstones.json
```

## 局域网 P2P（第二优先级）
- 发现：mDNS 广播 `_tripbook._tcp`（致敬梗：广播名字面就是喊 "Marco"，应答 "Polo"——若命名选 Polo 则协议名顺势统一）。
- 传输：本地 HTTP（仅同账号配对设备接受推送），配对=交换本地账号 ID + 首次扫码确认。
- 同步时机：App 前台时即时互推增量；离线变更落地后下次见面补同步。

## 登录（R16 的落地形态）
- 本地账号档案：昵称 + account_id（随机 UUID）+ 可选头像。多端手动填同一 account_id 即视为同账号。
- 同步授权信息（endpoint/key/密码）存系统安全存储（Android Keystore / iOS Keychain / Windows DPAPI），**不进 .tripbook、不进同步远端**。
