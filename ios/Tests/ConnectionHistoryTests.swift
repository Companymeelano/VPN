import XCTest

final class ConnectionHistoryTests: XCTestCase {
    func testRetainsOnlyBoundedRecentEvents() {
        var history = ConnectionHistory()
        for second in 1...105 {
            XCTAssertTrue(history.append(connected: second.isMultiple(of: 2), latencyMs: 42, timestamp: Int64(second)))
        }
        XCTAssertEqual(history.events.count, ConnectionHistory.maxEvents)
        XCTAssertEqual(history.events.first?.timestamp, 6)
    }

    func testRejectsDuplicateAndInvalidTimeAndDropsFutureOnClockRollback() {
        var history = ConnectionHistory()
        XCTAssertTrue(history.append(connected: true, latencyMs: 10, timestamp: 100))
        XCTAssertFalse(history.append(connected: false, latencyMs: nil, timestamp: 100))
        XCTAssertFalse(history.append(connected: true, latencyMs: 10, timestamp: 0))
        XCTAssertTrue(history.append(connected: false, latencyMs: nil, timestamp: 90))
        XCTAssertEqual(history.events.map(\.timestamp), [90])
    }

    func testLatencyOnlyRetainedForSuccessfulBoundedMeasurements() {
        var history = ConnectionHistory()
        XCTAssertTrue(history.append(connected: false, latencyMs: 12, timestamp: 1))
        XCTAssertTrue(history.append(connected: true, latencyMs: 120_001, timestamp: 2))
        XCTAssertTrue(history.append(connected: true, latencyMs: 80, timestamp: 3))
        XCTAssertNil(history.events[0].latencyMs)
        XCTAssertNil(history.events[1].latencyMs)
        XCTAssertEqual(history.events[2].latencyMs, 80)
    }

    func testVisibleFiltersExpiredAndFutureRows() {
        var history = ConnectionHistory()
        XCTAssertTrue(history.append(connected: true, latencyMs: nil, timestamp: 1))
        XCTAssertTrue(history.append(connected: false, latencyMs: nil, timestamp: 2))
        XCTAssertEqual(history.visible(now: 2 + ConnectionHistory.maxAgeSeconds).map(\.timestamp), [2])
    }

    func testCodableRoundTrip() throws {
        var history = ConnectionHistory()
        XCTAssertTrue(history.append(connected: true, latencyMs: 25, timestamp: 123))
        let decoded = try JSONDecoder().decode(ConnectionHistory.self, from: JSONEncoder().encode(history))
        XCTAssertEqual(decoded, history)
    }
}
