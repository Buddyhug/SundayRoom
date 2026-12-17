import XCTest
@testable import SundayRoomTV

final class M3UPlaylistTests: XCTestCase {
    func testParsesNamesAndGuideIdentifiers() {
        let playlist = """
        #EXTM3U
        #EXTINF:-1 tvg-id="sports.one" group-title="Sports, Live",Sports One
        #EXTGRP:Sports
        https://example.com/one.m3u8
        #EXTINF:-1 tvg-id="sports.two",Sports Two
        https://example.com/two.m3u8?token=fixture
        """

        let channels = M3UPlaylist.parse(playlist)
        XCTAssertEqual(channels.count, 2)
        XCTAssertEqual(channels[0].name, "Sports One")
        XCTAssertEqual(channels[0].guideID, "sports.one")
        XCTAssertEqual(channels[1].streamURL?.host, "example.com")
        XCTAssertEqual(channels[1].now, "No guide data")
    }

    func testSkipsInsecureAndMalformedEntries() {
        let playlist = """
        #EXTM3U
        #EXTINF:-1,Insecure
        http://example.com/live.m3u8
        #EXTINF:-1,Embedded credentials
        https://user:password@example.com/live.m3u8
        #EXTINF:-1,Valid
        https://example.com/live.m3u8
        """

        let channels = M3UPlaylist.parse(playlist)
        XCTAssertEqual(channels.map(\.name), ["Valid"])
    }

    func testCapsImportedChannels() {
        let entry = "#EXTINF:-1,Channel\nhttps://example.com/live.m3u8\n"
        let channels = M3UPlaylist.parse("#EXTM3U\n" + String(repeating: entry, count: 205))
        XCTAssertEqual(channels.count, M3UPlaylist.maximumChannels)
    }
}
