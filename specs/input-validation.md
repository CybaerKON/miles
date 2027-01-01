# 输入校验规范（各端一致）

> 所有客户端（Android / Windows / iOS / macOS / 鸿蒙 / Linux）共用同一份规则与同一组测试向量。
> 参考实现：Android `com.tripbook.app.util.Val`，Windows `TripBook.Util.InputRules`，Swift `shared-swift/TripBookKit/Validation.swift`。
> 语言包校验文案键：`val.money` / `val.coord` / `val.coordRange` / `val.age` / `val.height` / `val.weight` / `val.phone` / `val.required` / `val.tooLong`。

## 通用原则

1. **键入即净化（sanitize-on-type）**：数字类输入在 `onValueChange` / `TextChanged` 时过滤非法字符，再截断小数位；用户无法输入字母、中文或非法符号。
2. **失焦/保存时校验范围**：超出范围显示字段错误文案并禁止保存。
3. **小数点最多两位**：金额、身高、体重等小数输入最多保留 2 位小数（输入第 3 位直接忽略）。坐标允许 6 位小数（经纬度精度需要，属于唯一例外）。
4. **统一使用半角 `.` 作小数点**：中文输入法敲出的 `。`、`，` 在净化时替换为 `.` 或 `,`。
5. 文本类字段按最大长度截断或报错（见下表）。

## 字段规则

| 字段 | 类型 | sanitize（输入时） | 合法条件 | 错误文案键 |
|---|---|---|---|---|
| 金额 cost | 小数(2位) | 只留数字和第一个 `.`；`。`→`.`；小数位截到 2；整数位截到 6 | `^[0-9]{1,6}(\.[0-9]{1,2})?$`，空串视为 0 | `val.money` |
| 身高 height (cm) | 小数(2位) | 数字 + 一个 `.`，小数位 ≤2 | 20 ≤ v ≤ 300 | `val.height` |
| 体重 weight (kg) | 小数(2位) | 数字 + 一个 `.`，小数位 ≤2 | 1 ≤ v ≤ 500 | `val.weight` |
| 年龄 age | 整数 | 只留数字，最多 3 位 | 0 ≤ v ≤ 150 | `val.age` |
| 坐标 coord | `lat,lng` | 只留数字、`.`、`,`、`-`、空格；`，`→`,` | 两个数，lat ∈ [-90,90]，lng ∈ [-180,180]，各 ≤6 位小数；空串合法（表示不设坐标） | `val.coord` / `val.coordRange` |
| 电话 contact | 文本 | 只留数字、`+`、`-`、空格，最长 20 | 空串合法；非空需 5–20 位且至少 5 个数字 | `val.phone` |
| 标题 title | 文本 | 原样，最长 100 | 非空且 ≤100 | `val.required` / `val.titleTooLong` |
| 日期区间 | 日期 | 由日期选择器产生，不接受手输 | 结束日期为空或 ≥ 开始日期 | `plan.dateOrder` |
| 开始时间 | 时间 | 由时间选择器产生（12 小时钟面 + 上午/下午，存储 24 小时 `HH:mm`） | 必填，`00:00`–`23:59` | `val.required` |
| 结束时间 | 时间 | 同上，可清空 | 为空或晚于开始时间 | —（允许跨午夜不校验） |
| 地点 place | 文本 | 原样，最长 120 | 非空 | `val.required` |
| 备注文字块 | 多行文本 | 原样，单块最长 5000 | 空块保存时丢弃 | `val.tooLong` |

## 测试向量（各端单测/自检共用）

```
Money:  "12.345" -> sanitize "12.34"  valid ; "abc12" -> "12" valid ; "12.5.6" -> "12.56" ; "0" valid ; "-5" -> "5"
Height: "175.555" -> sanitize "175.55" valid ; "19" invalid ; "300" valid ; "300.01" invalid
Weight: "65.25" valid ; "0.9" invalid ; "500" valid
Age:    "28" valid ; "28.5" -> "285" invalid ; "151" invalid
Coord:  "27.1191, 100.1701" valid ; "27.1，100.2" -> "27.1,100.2" valid ; "91,0" invalid range ;
        "27.1191123,100.1" -> sanitize "27.119112,100.1"
Phone:  "+86 138-0000-0000" valid ; "abc" -> sanitize "" invalid(non-empty requirement only if digits<5)
```

## 日期 / 时间选择

- **日期输入一律不得手打**：点击日期字段弹出二级日历（可选年 / 月 / 日），空值显示 `picker.date` 占位。
- **时间输入一律不得手打**：点击时间字段弹出 12 小时制钟面（两圈：外圈 1–12 小时，内圈 00/05/…/55 分钟），带 上午/下午 切换；存储为 24 小时 `HH:mm`，展示为 `HH:mm`。
- Android 用 Material3 `DatePickerDialog` + `TimePicker`（`is24Hour=false`，自建上午/下午按钮）。
- Windows 用 WinUI `CalendarDatePicker` + `TimePicker`（`ClockIdentifier="12HourClock"`）。

## 显示格式

- 金额展示：`¥` + 最多两位小数并去掉尾随 0（`140.00 → ¥140`，`12.50 → ¥12.5`，`12.55 → ¥12.55`），千分位不加分隔符（各端一致）。
- 时间展示：条目卡片左侧时间列显示 `HH:mm`（加粗，≥13sp/13pt），下方显示结束时间 `HH:mm`（次要色，小一号）。
