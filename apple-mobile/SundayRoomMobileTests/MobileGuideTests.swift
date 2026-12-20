import XCTest
@testable import SundayRoomMobile

final class MobileGuideTests: XCTestCase {
    private let firstURL = URL(string: "https://example.com/first.m3u8")!
    private let secondURL = URL(string: "https://example.com/second.m3u8")!

    func testBrowsingDoesNotRetuneCurrentChannel() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)
        XCTAssertEqual(guide.select("sample.local"), .unavailable)
        XCTAssertEqual(guide.playingID, "sample.redzone")
        XCTAssertEqual(guide.select("sample.redzone"), .alreadyPlaying)
    }

    func testSelectingAssignedChannelTunesExactlyOnce() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)
        guide.channels[1].streamURL = secondURL
        XCTAssertEqual(guide.select("sample.local"), .tune(secondURL))
        XCTAssertEqual(guide.playingID, "sample.local")
        XCTAssertEqual(guide.select("sample.local"), .alreadyPlaying)
    }

    func testGuideImportOnlyUpdatesProgramData() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)
        let imported = GuideChannel(id: "imported", name: "Sports One", now: "No guide data", next: "No guide data", streamURL: secondURL, guideID: "sports.one")
        _ = guide.appendImported([imported])
        let start = Date(timeIntervalSince1970: 1_767_225_600)
        let programmes = [GuideProgramme(channelID: "sports.one", start: start.addingTimeInterval(-60), stop: start.addingTimeInterval(60), title: "Football")]
        XCTAssertEqual(guide.applyGuide(programmes, at: start), 1)
        XCTAssertEqual(guide.channels.last?.now, "Football")
        XCTAssertEqual(guide.playingID, "sample.redzone")
    }
}
