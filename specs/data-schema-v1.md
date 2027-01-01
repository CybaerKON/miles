# 02 · 数据规范 v1（草案——各端实现的单一事实源）

> 本文件定义 `.tripbook` 包与行程数据的结构。**定稿前各端不动工**；fixtures/ 下放同一组测试数据供跨端一致性测试。

## 顶层结构（`.tripbook` = zip 包）

```
manifest.json
trips/<trip-uuid>.json
media/<item-uuid>/<sha256>.<ext>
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
          "cost": 140,
          "transport_mode": null,      // 仅 transport 条目：bus | taxi | train | flight | walk | ...
          "note_blocks": [             // 图文混排：有序块
            { "type": "text", "content": "再爬约 200 级台阶到 4,680m" },
            { "type": "image", "media": "<sha256>" }
          ],
          "updated_at": "..."
        },
        { "id": "uuid", "kind": "transport", "time_start": "08:30",
          "time_end": "09:00", "place": "游客中心→索道下站",
          "transport_mode": "bus", "cost": 20, "note_blocks": [], "updated_at": "..." }
      ]
    }
  ]
}
```

## 规则

1. 条目排序：`date` → `time_start`（"上午"等模糊时段在录入时由 UI 转具体时间）。
2. `kind` 枚举：`activity / transport / meal / other`（可扩展，枚举随 manifest.version 提升）。
3. `cost`：整数（元），0 允许。
4. `note_blocks`：有序数组保图文顺序；图片以 sha256 引用 media/。
5. 媒体引用计数：导入时按引用收集，孤儿媒体丢弃。
6. 同步合并：字段级 last-write-wins（以 `updated_at` 为准），删除以墓碑标记。
7. 每次旅程一个独立 JSON——删除计划即删文件+媒体目录 ✓（R6）。

## 待确认

- `coord.source` 枚举（amap/google/gps…）与坐标系转换（高德=GCJ-02，需标注并在展示端统一）。
- 个人资料（R18）是否进 `.tripbook` 包：**建议不进**（隐私），存设备本地+仅局域网同步。
