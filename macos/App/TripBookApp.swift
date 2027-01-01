import SwiftUI

@main
struct TripBookMacApp: App {
    var body: some Scene {
        WindowGroup("TripBook") { RootTabView() }
            .frame(minWidth: 720, minHeight: 480)
    }
}

struct RootTabView: View {
    var body: some View {
        NavigationSplitView {
            List(selection: .constant(0)) {
                Label("旅行计划", systemImage: "suitcase.fill").tag(0)
                Label("热力图", systemImage: "map.fill").tag(1)
                Label("我的", systemImage: "person.fill").tag(2)
            }
            .listStyle(.sidebar)
            .navigationSplitViewColumnWidth(180)
        } detail: {
            PlanListView()
        }
    }
}

struct PlanListView: View {
    var trips: [Trip] { TripStore.loadAll() }
    var body: some View {
        List(trips) { t in
            VStack(alignment: .leading) {
                Text(t.title).font(.headline)
                Text("\(t.dateStart) – \(t.dateEnd ?? "")  ·  ¥\(t.totalCost)")
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
        .navigationTitle("旅行计划")
    }
}
