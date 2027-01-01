import SwiftUI

@main
struct TripBookApp: App {
    var body: some Scene {
        WindowGroup { RootTabView() }
    }
}

struct RootTabView: View {
    var body: some View {
        TabView {
            PlanListView().tabItem { Label("旅行计划", systemImage: "suitcase.fill") }
            PlaceholderView(title: "热力图").tabItem { Label("热力图", systemImage: "map.fill") }
            MineView().tabItem { Label("我的", systemImage: "person.fill") }
        }
    }
}

struct PlanListView: View {
    var trips: [Trip] { TripStore.loadAll() }
    var body: some View {
        NavigationStack {
            List(trips) { t in
                VStack(alignment: .leading) {
                    Text(t.title).font(.headline)
                    Text("\(t.dateStart) – \(t.dateEnd ?? "")").font(.caption).foregroundStyle(.secondary)
                }
            }
            .navigationTitle("旅行计划")
        }
    }
}

struct PlaceholderView: View {
    let title: String
    var body: some View { ContentUnavailableView(title, systemImage: "chart.bar.fill") }
}

struct MineView: View {
    var body: some View {
        NavigationStack {
            List {
                Section("账号") { Text("登录 / 本地账号 · 同步 WebDAV·S3·夸克·局域网") }
                Section("数据") { Label("导入旅行计划（.tripbook）", systemImage: "square.and.arrow.down") }
                Section("个人资料") { Text("姓名 · 过敏史 · 紧急电话 · 常驻锁屏") }
                Section("设置") { Text("通知 · 灵动岛推送 · 关于") }
            }
            .navigationTitle("我的")
        }
    }
}
