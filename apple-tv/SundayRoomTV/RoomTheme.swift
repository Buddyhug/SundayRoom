import Foundation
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

    static var divisions: [String] {
        catalog.reduce(into: [String]()) { groups, theme in
            if !groups.contains(theme.division) { groups.append(theme.division) }
        }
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

struct RoomThemePicker: View {
    @Binding var selection: String
    @Environment(\.dismiss) private var dismiss
    @State private var candidate: RoomTheme
    @State private var division: String

    init(selection: Binding<String>) {
        _selection = selection
        let saved = RoomTheme.resolve(selection.wrappedValue)
        _candidate = State(initialValue: saved)
        _division = State(initialValue: saved.division)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 32) {
            Text("Team themes").font(.largeTitle.bold())
            HStack(alignment: .top, spacing: 48) {
                ScrollView {
                    VStack(spacing: 16) {
                        ForEach(RoomTheme.divisions, id: \.self) { group in
                            Button {
                                division = group
                                if let first = RoomTheme.catalog.first(where: { $0.division == group }) {
                                    let saved = RoomTheme.resolve(selection)
                                    candidate = saved.division == group ? saved : first
                                }
                            } label: {
                                HStack {
                                    Text(group == "SundayRoom" ? "Classic & league" : group)
                                    Spacer()
                                    if division == group { Image(systemName: "chevron.right") }
                                }
                            }
                        }
                    }.padding(24)
                }.frame(width: 465)

                VStack(alignment: .leading, spacing: 20) {
                    ForEach(RoomTheme.catalog.filter { $0.division == division }) { room in
                        Button {
                            candidate = room
                        } label: {
                            HStack {
                                Circle().fill(Color(roomHex: room.primary)).frame(width: 28, height: 28)
                                Circle().fill(Color(roomHex: room.secondary)).frame(width: 28, height: 28)
                                Text(room.name)
                                Spacer()
                                if room == candidate { Image(systemName: "checkmark") }
                            }
                        }
                    }
                    VStack(alignment: .leading, spacing: 14) {
                        Text(candidate.name).font(.title2.bold()).foregroundStyle(Color(roomHex: candidate.accent))
                        Text("Game Day   /   Live Guide   /   Playback").font(.caption)
                    }
                    .padding(28)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color(roomHex: candidate.raised), in: RoundedRectangle(cornerRadius: 22))
                    HStack(spacing: 32) {
                        Button("Apply theme") {
                            selection = candidate.id
                            dismiss()
                        }.buttonStyle(.borderedProminent)
                        Button("Cancel") { dismiss() }
                    }
                }
                .padding(32)
                .background(Color(roomHex: candidate.surface), in: RoundedRectangle(cornerRadius: 24))
            }
        }
        .padding(56)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(Color(roomHex: candidate.background).ignoresSafeArea())
        .preferredColorScheme(.dark)
        .onExitCommand { dismiss() }
    }
}
