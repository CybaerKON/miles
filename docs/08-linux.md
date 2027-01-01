# 08 · Linux 支持（Debian / Ubuntu）决策稿

> 用户需求：增加 Linux 支持，主要 Debian 与 Ubuntu。原则不变：**各端原生**。

## 工具包选型（Linux 桌面的"原生"即 GTK）

| 方案 | 判断 |
|---|---|
| **GTK 4 + Gir.Core（C# 绑定）** ✅ | GTK 是 GNOME/Ubuntu 的原生工具包；Gir.Core 让我们**复用 C# 模型与 .tripbook 编解码**（与 Windows 端共享同一套 Models），UI 用 GTK4 原生控件写 |
| Avalonia / MAUI | 交叉平台 UI——非"系统原生"，与项目铁律冲突，不用 |
| Rust + gtk4-rs / C | 原生度最高，但要引入第二套后端语言，模型重复实现；放弃 |

## 落地形态
- `linux/TripBook.Gtk/`：net9.0 + `GirCore.Gtk-4.0`，UI 用 GTK4 原生控件实现与 Windows 端一致的三栏结构。
- 模型共享：抽 `shared-csharp/`（Models + TripBookCodec），Windows 与 Linux 两端 csproj 均以 `<Compile Include>` 链接同一份源文件（编译期共享，不打包 DLL）。
- 存储/同步/语言包逻辑与 Windows 相同（`%LOCALAPPDATA%` 在 Linux 即 `~/.local/share/TripBook/`）。
- 发布：`.deb` 包（Debian/Ubuntu 双兼容）+ GitHub Actions `ubuntu-latest` 构建，产物分开放（`miles-linux-deb`）。

## 排期
M1.5（Windows M1 验证通过后）：抽 shared-csharp → Linux GTK 骨架可编译 → CI 加 linux job。
