import Foundation

// TripBookKit —— iOS / macOS 共享领域模型，与 specs/data-schema-v1.md 同构。

public enum EntryKind: String, Codable, Sendable {
    case activity, transport, meal, other
}

public struct Coord: Codable, Hashable, Sendable {
    public var lat: Double
    public var lng: Double
    public var source: String
    public init(lat: Double, lng: Double, source: String = "amap") {
        self.lat = lat; self.lng = lng; self.source = source
    }
}

public struct NoteBlock: Codable, Hashable, Sendable {
    public var type: String          // "text" | "image" | "video"
    public var content: String?
    public var media: String?
}

public struct TripItem: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var kind: EntryKind
    public var timeStart: String
    public var timeEnd: String?
    public var place: String
    public var coord: Coord?
    public var cost: Double
    public var transportMode: String?
    public var noteBlocks: [NoteBlock]
    public var updatedAt: String

    enum CodingKeys: String, CodingKey {
        case id, kind, coord, cost, place
        case timeStart = "time_start"
        case timeEnd = "time_end"
        case transportMode = "transport_mode"
        case noteBlocks = "note_blocks"
        case updatedAt = "updated_at"
    }
}

public struct Day: Codable, Hashable, Sendable {
    public var date: String
    public var items: [TripItem]
}

public struct Trip: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var title: String
    public var dateStart: String
    public var dateEnd: String?
    public var createdAt: String
    public var updatedAt: String
    public var days: [Day]

    enum CodingKeys: String, CodingKey {
        case id, title, days
        case dateStart = "date_start"
        case dateEnd = "date_end"
        case createdAt = "created_at"
        case updatedAt = "updated_at"
    }

    /// R11：date+time_start 自动排序的扁平视图
    public var sortedItems: [(String, TripItem)] {
        days.sorted { $0.date < $1.date }
            .flatMap { d in d.items.sorted { $0.timeStart < $1.timeStart }.map { (d.date, $0) } }
    }

    /// R12：预算自动加和
    public var totalCost: Double { days.reduce(0) { $0 + $1.items.reduce(0) { $0 + $1.cost } } }
}
