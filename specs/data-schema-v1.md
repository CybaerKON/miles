# 02 · 数据规范 v1（草案——各端实现的单一事实源）

> 本文件定义 `.tripbook` 包与行程数据的结构。**定稿前各端不动工**；fixtures/ 下放同一组测试数据供跨端一致性测试。

## 顶层结构（`.tripbook` = zip 包）

```
manifest.json
trips/<trip-id>.json
media/<uuid>.<ext>          （仅该计划实际引用的照片/动图/视频）
```

## manifest.json

```json
{
  "format_version": 1,
  "app_version": "0.1.0",
  "trips": [
    { "id": "uuid", "title": "丽江 8 日", "date_start": "2026-12-15",
      "date_end": "2026-12-22", "updated_at": "2026-12-20T14:17:00+08:00",
      "checksum": "sha256:..." }
  ]
}
```

## trip-<uuid>.json

```json
{
  "id": "uuid",
  "title": "丽江 8 日",
  "date_start": "2026-12-15", "date_end": "2026-12-22",
  "created_at": "...", "updated_at": "...",
  "days": [
    {
      "date": "2026-12-18",
      "items": [
        {
          "id": "uuid",
          "kind": "activity",          // activity | transport | meal | other
          "time_start": "09:00",       // 排序键：date+time_start
          "time_end": "11:30",
          "place": "冰川公园大索道",
          "coord": { "lat": 27.119, "lng": 100.170, "source": "amap" },
          "cost": 140.00,
          "transport_mode": null,      // 仅 transport 条目：bus | taxi | train | flight | walk | ...
          "note_blocks": [             // 图文混排：有序块（顺序即展示顺序）
            { "type": "text", "content": "再爬约 200 级台阶到 4,680m" },
            { "type": "image", "media": "<uuid>.jpg" },
            { "type": "text", "content": "山顶风大，注意保暖" },
            { "type": "video", "media": "<uuid>.mp4" }
          ],
          "updated_at": "..."
        },
        { "id": "uuid", "kind": "transport", "time_start": "08:30",
          "time_end": "09:00", "place": "游客中心→索道下站",
          "transport_mode": "bus", "cost": 20.5, "note_blocks": [], "updated_at": "..." }
      ]
    }
  ]
}
```

## 规则

1. 条目排序：`date` → `time_start`（"上午"等模糊时段在录入时由 UI 转具体时间）。
2. `kind` 枚举：`activity / transport / meal / other`（可扩展，枚举随 manifest.version 提升）。
3. `cost`：数字（元），0 允许，**最多两位小数**；各端统一用两位小数精度校验（见 `specs/input-validation.md`）。
4. `note_blocks`：有序数组，顺序即正文展示顺序（文字与图片/视频可任意穿插，微信公众号式）；`type` 取值：
   - `text`：`content` 为正文段落（保留换行）；
   - `image`：`media` 为该计划 `media/` 目录内的文件名（jpg/png/webp/**gif 动图**/heic）；
   - `video`：`media` 为短视频或 Live Photo 的动态部分（mp4/mov），展示端自动循环静音播放。
5. 媒体引用计数：导出时只打包被引用的媒体；导入时按引用收集，缺失文件忽略不报错。媒体统一带扩展名，导入导出保留原扩展名。
6. 同步合并：字段级 last-write-wins（以 `updated_at` 为准），删除以墓碑标记。
7. 每次旅程一个独立 JSON——删除计划即删文件+媒体目录 ✓（R6）。
8. 导出粒度：可导出**单个计划**、**所选多个计划**、**全部计划**，三者都是同一 `.tripbook` zip 格式（`manifest.trips` 里放 1..n 个）。导入同时兼容旧版裸 JSON（单个 trip 对象）。
9. 列表折叠展示规则（各端一致）：卡片左侧时间列（开始时间加粗 + 结束时间次行）；标题 ≥ 15sp/15pt 加粗；备注正文默认最多 2 行省略；图片横排最多 3 张缩略图 + 末尾 `+N` 计数块，点任意图进入全屏翻页；点击卡片进入详情页看全部字段与完整图文备注。

## 待确认

- `coord.source` 枚举（amap/google/gps…）与坐标系转换（高德=GCJ-02，需标注并在展示端统一）。
- 个人资料（R18）是否进 `.tripbook` 包：**建议不进**（隐私），存设备本地+仅局域网同步。
