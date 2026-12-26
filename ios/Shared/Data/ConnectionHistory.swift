import Foundation

/// Small, local-only VPN event history shared by the app and Packet Tunnel extension.
/// It intentionally stores no node id, label, host, IP, network name, or error text.
struct ConnectionHistory: Codable, Equatable {
    struct Event: Codable, Equatable, Identifiable {
        let id: UUID
        let connected: Bool
        let latencyMs: Int64?
        let timestamp: Int64

        init(connected: Bool, latencyMs: Int64?, timestamp: Int64, id: UUID = UUID()) {
            self.id = id
            self.connected = connected
            self.latencyMs = latencyMs.flatMap { connected && (0...120_000).contains($0) ? $0 : nil }
            self.timestamp = timestamp
        }
    }

    static let maxEvents = 100
    static let maxAgeSeconds: Int64 = 7 * 24 * 60 * 60
    private(set) var events: [Event] = []

    @discardableResult
    mutating func append(connected: Bool, latencyMs: Int64?, timestamp: Int64) -> Bool {
        guard timestamp > 0 else { return false }
        // A wall-clock rollback makes ordering and age claims ambiguous; reset rather than preserve
        // misleading future events. Timestamps for a repeated callback are ignored.
        if let latest = events.last {
            if timestamp == latest.timestamp { return false }
            if timestamp < latest.timestamp { events.removeAll() }
        }
        events.append(Event(connected: connected, latencyMs: latencyMs, timestamp: timestamp))
        if events.count > Self.maxEvents {
            events.removeFirst(events.count - Self.maxEvents)
        }
        return true
    }

    func visible(now: Int64) -> [Event] {
        guard now > 0 else { return [] }
        return events.filter { $0.timestamp <= now && now - $0.timestamp <= Self.maxAgeSeconds }
    }

    mutating func prune(now: Int64) {
        events = visible(now: now)
    }

    mutating func clear() {
        events.removeAll()
    }
}

/// App Group persistence wrapper. The timeline is strictly on-device and bounded by count and age.
enum ConnectionHistoryStore {
    private static let key = "meelano.connectionHistory.v1"

    static func load(now: Int64 = Int64(Date().timeIntervalSince1970)) -> ConnectionHistory {
        guard let data = SharedStore.defaults.data(forKey: key),
              var history = try? JSONDecoder().decode(ConnectionHistory.self, from: data) else {
            return ConnectionHistory()
        }
        history.prune(now: now)
        return history
    }

    static func record(connected: Bool, latencyMs: Int64? = nil,
                       now: Int64 = Int64(Date().timeIntervalSince1970)) {
        var history = load(now: now)
        guard history.append(connected: connected, latencyMs: latencyMs, timestamp: now),
              let data = try? JSONEncoder().encode(history) else { return }
        SharedStore.defaults.set(data, forKey: key)
    }

    static func clear() {
        SharedStore.defaults.removeObject(forKey: key)
    }
}
