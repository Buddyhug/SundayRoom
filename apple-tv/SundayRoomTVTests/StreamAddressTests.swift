import XCTest
@testable import SundayRoomTV

final class StreamAddressTests: XCTestCase {
    func testAcceptsHTTPSAndTrimsOuterWhitespace() {
        let url = StreamAddress.url(from: "  https://example.com/live.m3u8?token=fixture  ")
        XCTAssertEqual(url?.absoluteString, "https://example.com/live.m3u8?token=fixture")
    }

    func testRejectsHTTPAndFileURLs() {
        XCTAssertNil(StreamAddress.url(from: "http://example.com/live.m3u8"))
        XCTAssertNil(StreamAddress.url(from: "file:///tmp/live.m3u8"))
    }

    func testRejectsEmbeddedCredentialsAndMissingHost() {
        XCTAssertNil(StreamAddress.url(from: "https://user:password@example.com/live.m3u8"))
        XCTAssertNil(StreamAddress.url(from: "https:///live.m3u8"))
        XCTAssertNil(StreamAddress.url(from: ""))
    }
}
