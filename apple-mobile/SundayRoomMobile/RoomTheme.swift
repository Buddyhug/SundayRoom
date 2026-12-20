import SwiftUI

struct RoomTheme: Decodable, Identifiable, Equatable {
    let id, name, division: String
    let primary, secondary, accent, background, surface, raised: String

    static let classic = RoomTheme(
        id: "classic", name: "SundayRoom Classic", division: "SundayRoom",
        primary: "#BFF65B", secondary: "#C9B9FF", accent: "#BFF65B",
        background: "#101412", surface: "#18201A", raised: "#222C24"
    )

    static let catalog: [RoomTheme] = {
        guard let url = Bundle.main.url(forResource: "room-themes", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let themes = try? JSONDecoder().decode([RoomTheme].self, from: data),
              themes.contains(where: { $0.id == classic.id }) else { return [classic] }
        return themes
    }()

    static func resolve(_ id: String) -> RoomTheme {
        catalog.first { $0.id == id } ?? classic
    }
}

extension Color {
    init(roomHex hex: String) {
        let rgb = UInt32(hex.dropFirst(), radix: 16) ?? 0xffffff
        self.init(.sRGB, red: Double((rgb >> 16) & 255) / 255,
                  green: Double((rgb >> 8) & 255) / 255,
                  blue: Double(rgb & 255) / 255, opacity: 1)
    }
}
