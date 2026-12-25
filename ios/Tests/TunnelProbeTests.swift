import XCTest

final class TunnelProbeTests: XCTestCase {
    func testPartialFastProofIsUsableButNotCleanOrPlatformBlocked() {
        let result = TunnelProbe.Result(
            ok: ["google": true],
            latencyMs: ["google": 42],
            at: 1,
            completed: ["google"]
        )
        XCTAssertTrue(result.usable)
        XCTAssertFalse(result.clean)
        XCTAssertFalse(result.platformBlocked)
        XCTAssertEqual(result.verdict, "partial")
    }

    func testCompleteCloudflareOnlyProofIsPlatformBlocked() {
        let result = TunnelProbe.Result(
            ok: ["cloudflare": true, "google": false, "gstatic": false],
            latencyMs: ["cloudflare": 35, "google": 1200, "gstatic": 900],
            at: 2,
            completed: ["cloudflare", "google", "gstatic"]
        )
        XCTAssertTrue(result.usable)
        XCTAssertTrue(result.platformBlocked)
        XCTAssertEqual(result.verdict, "platform_blocked")
    }

    func testNoExactResponseIsDead() {
        let result = TunnelProbe.Result(
            ok: ["cloudflare": false, "google": false, "gstatic": false],
            latencyMs: [:],
            at: 3,
            completed: ["cloudflare", "google", "gstatic"]
        )
        XCTAssertFalse(result.usable)
        XCTAssertEqual(result.verdict, "dead")
    }
}
