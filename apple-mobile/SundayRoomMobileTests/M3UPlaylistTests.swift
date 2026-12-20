import XCTest
@testable import SundayRoomMobile

final class M3UPlaylistTests: XCTestCase {
    func testParsesOnlyCredentialFreeHTTPSChannels() {
        let playlist = """
        #EXTM3U
        #EXTINF:-1 tvg-id="sports.one",Sports One
        https://example.com/one.m3u8
        #EXTINF:-1,Insecure
        http://example.com/nope.m3u8
        #EXTINF:-1,Credential
        https://user:password@example.com/nope.m3u8
        """
        let channels = M3UPlaylist.parse(playlist)
        XCTAssertEqual(channels.map(\.name), ["Sports One"])
        XCTAssertEqual(channels.first?.guideID, "sports.one")
    }
}
