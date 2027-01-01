import Foundation

/// R6：每次旅程一个独立目录；R5：.tripbook JSON 编解码。
/// iOS: Application Support/TripBook/trips/<id>/trip.json
/// macOS: ~/Library/Application Support/TripBook/trips/<id>/trip.json
public enum TripStore {
    public static var root: URL {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("TripBook", isDirectory: true)
    }

    static func tripDir(_ id: String) -> URL { root.appendingPathComponent("trips/\(id)", isDirectory: true) }

    public static func loadAll() -> [Trip] {
        let dir = root.appendingPathComponent("trips", isDirectory: true)
        guard let sub = try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) else { return [] }
        return sub.compactMap { url in
            guard let data = try? Data(contentsOf: url.appendingPathComponent("trip.json")),
                  let trip = try? JSONDecoder().decode(Trip.self, from: data) else { return nil }
            return trip
        }
        .sorted { $0.dateStart > $1.dateStart }
    }

    @discardableResult
    public static func save(_ trip: Trip) throws -> URL {
        let dir = tripDir(trip.id)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let enc = JSONEncoder(); enc.outputFormatting = [.prettyPrinted, .sortedKeys]
        let url = dir.appendingPathComponent("trip.json")
        try enc.encode(trip).write(to: url)
        return url
    }

    public static func delete(_ id: String) throws {
        let dir = tripDir(id)
        if FileManager.default.fileExists(atPath: dir.path) {
            try FileManager.default.removeItem(at: dir)
        }
    }
}
