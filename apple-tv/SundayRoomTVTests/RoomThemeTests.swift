import XCTest
@testable import SundayRoomTV

final class RoomThemeTests: XCTestCase {
    func testCatalogShipsInAppAndKeepsBothPresets() {
        let rooms = RoomTheme.catalog
        XCTAssertEqual(rooms.count, 34)
        XCTAssertEqual(Set(rooms.map(\.id)).count, rooms.count)
        XCTAssertEqual(RoomTheme.resolve("classic"), .classic)
        XCTAssertEqual(RoomTheme.resolve("league").name, "Doo Doo & Chuckles")
        XCTAssertEqual(RoomTheme.resolve("NYG").name, "New York Giants")
        XCTAssertEqual(RoomTheme.resolve("unknown"), .classic)
        let divisions = RoomTheme.divisions.filter { $0 != "SundayRoom" }
        XCTAssertEqual(divisions.count, 8)
        for division in divisions {
            XCTAssertEqual(rooms.filter { $0.division == division }.count, 4)
        }
    }
}
