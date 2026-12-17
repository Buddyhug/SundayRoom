import XCTest
@testable import SundayRoomTV

final class GuideStateTests: XCTestCase {
    private let firstURL = URL(string: "https://example.com/first.m3u8")!
    private let secondURL = URL(string: "https://example.com/second.m3u8")!

    func testSelectingUnassignedChannelPreservesPlayback() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)
        XCTAssertEqual(guide.playingID, "sample.redzone")

        XCTAssertEqual(guide.select("sample.local"), .unavailable)
        XCTAssertEqual(guide.selectedID, "sample.local")
        XCTAssertEqual(guide.playingID, "sample.redzone")
    }

    func testSelectingAssignedChannelIsExplicitTune() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)
        _ = guide.select("sample.local")
        guide.assignSelected(secondURL)
        _ = guide.select("sample.redzone")

        XCTAssertEqual(guide.select("sample.local"), .tune(secondURL))
        XCTAssertEqual(guide.playingID, "sample.local")
    }

    func testReselectingPlayingChannelDoesNotRetune() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)

        XCTAssertEqual(guide.select("sample.redzone"), .alreadyPlaying)
        XCTAssertEqual(guide.playingID, "sample.redzone")
    }

    func testCustomChannelHasNoInventedGuideDataAndCanStop() {
        var guide = GuideState.sample
        let id = guide.addChannel(name: "  My channel  ", url: firstURL)
        XCTAssertNotNil(id)
        XCTAssertEqual(guide.selectedChannel?.name, "My channel")
        XCTAssertEqual(guide.selectedChannel?.now, "No guide data")
        XCTAssertEqual(guide.playingID, id)
        guide.stop()
        XCTAssertNil(guide.playingID)
        XCTAssertEqual(guide.selectedID, id)
    }

    func testImportedChannelsDoNotChangeSelectionOrPlayback() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)
        let imported = GuideChannel(id: "imported", name: "Imported", now: "No guide data", next: "No guide data", streamURL: secondURL)

        XCTAssertEqual(guide.appendImported([imported]), 1)
        XCTAssertEqual(guide.selectedID, "sample.redzone")
        XCTAssertEqual(guide.playingID, "sample.redzone")
        XCTAssertEqual(guide.channels.last?.name, "Imported")
    }

    func testXMLTVUpdatesGuideWithoutChangingPlayback() {
        var guide = GuideState.sample
        guide.assignSelected(firstURL)
        let xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <channel id="sample.redzone"><display-name>RedZone</display-name></channel>
          <programme channel="sample.redzone"><title>Live football</title></programme>
          <programme channel="sample.redzone"><title>Postgame</title></programme>
        </tv>
        """

        guide.applyGuide(XMLTVGuideParser.apply(xml, to: guide.channels))

        XCTAssertEqual(guide.playingID, "sample.redzone")
        XCTAssertEqual(guide.selectedChannel?.now, "Live football")
        XCTAssertEqual(guide.selectedChannel?.next, "Postgame")
    }
}
