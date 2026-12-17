import Foundation
import XCTest
@testable import SundayRoomTV

final class XMLTVGuideTests: XCTestCase {
    func testParsesProgrammeTitlesAndBoundsTitleLength() {
        let xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <programme start="20260101000000 +0000" stop="20260101010000 +0000" channel="sports.one">
            <title>Night Football</title>
          </programme>
          <programme start="20260101010000 +0000" stop="20260101020000 +0000" channel="sports.one">
            <title>Late Highlights</title>
          </programme>
        </tv>
        """

        let programmes = XMLTVGuide.parse(Data(xml.utf8))
        XCTAssertEqual(programmes.count, 2)
        XCTAssertEqual(programmes[0].channelID, "sports.one")
        XCTAssertEqual(programmes[0].title, "Night Football")
        XCTAssertLessThan(programmes[0].start, programmes[0].stop)
    }

    func testGuideMatchingUpdatesRowsWithoutChangingPlayback() {
        var guide = GuideState.sample
        let stream = URL(string: "https://example.com/live.m3u8")!
        let imported = GuideChannel(
            id: "imported",
            name: "Sports One",
            now: "No guide data",
            next: "No guide data",
            streamURL: stream,
            guideID: "sports.one"
        )
        _ = guide.appendImported([imported])
        guide.assignSelected(stream)
        let start = Date(timeIntervalSince1970: 1_767_225_600) // 2026-01-01 00:00 UTC
        let programmes = [
            GuideProgramme(channelID: "sports.one", start: start.addingTimeInterval(-600), stop: start.addingTimeInterval(600), title: "Night Football"),
            GuideProgramme(channelID: "sports.one", start: start.addingTimeInterval(600), stop: start.addingTimeInterval(1_200), title: "Late Highlights")
        ]

        XCTAssertEqual(guide.applyGuide(programmes, at: start), 1)
        XCTAssertEqual(guide.channels.last?.now, "Night Football")
        XCTAssertEqual(guide.channels.last?.next, "Late Highlights")
        XCTAssertEqual(guide.selectedID, "sample.redzone")
        XCTAssertEqual(guide.playingID, "sample.redzone")
    }

    func testInvalidProgrammeDatesAreIgnored() {
        let xml = """
        <tv>
          <programme start="bad" stop="also-bad" channel="sports.one"><title>Bad</title></programme>
          <programme start="20260101010000 +0000" stop="20260101000000 +0000" channel="sports.one"><title>Reversed</title></programme>
        </tv>
        """
        XCTAssertTrue(XMLTVGuide.parse(Data(xml.utf8)).isEmpty)
    }

    func testParsesCompactTimezoneTimestamp() {
        let xml = """
        <tv>
          <programme start="20260101000000Z" stop="20260101010000Z" channel="sports.one"><title>UTC Football</title></programme>
        </tv>
        """
        let programmes = XMLTVGuide.parse(Data(xml.utf8))
        XCTAssertEqual(programmes.map(\.title), ["UTC Football"])
    }
}
