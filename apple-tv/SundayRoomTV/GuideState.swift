import Foundation

struct GuideChannel: Identifiable, Equatable {
    let id: String
    let name: String
    let now: String
    let next: String
    var streamURL: URL?
    var guideID: String? = nil
}

enum GuideSelection: Equatable {
    case unavailable
    case alreadyPlaying
    case tune(URL)
}

struct GuideState {
    var channels: [GuideChannel]
    var selectedID: String
    private(set) var playingID: String?

    static let sample = GuideState(
        channels: [
            GuideChannel(id: "sample.redzone", name: "RedZone", now: "Sample live football", next: "Sample highlights"),
            GuideChannel(id: "sample.local", name: "Local Sports", now: "Sample pregame", next: "Sample game"),
            GuideChannel(id: "sample.recap", name: "Sports Recap", now: "Sample recap", next: "Sample analysis")
        ],
        selectedID: "sample.redzone"
    )

    var selectedChannel: GuideChannel? {
        channels.first { $0.id == selectedID }
    }

    var playingChannel: GuideChannel? {
        channels.first { $0.id == playingID }
    }

    mutating func select(_ id: String) -> GuideSelection {
        guard let channel = channels.first(where: { $0.id == id }) else { return .unavailable }
        selectedID = id
        guard let url = channel.streamURL else { return .unavailable }
        if playingID == id { return .alreadyPlaying }
        playingID = id
        return .tune(url)
    }

    mutating func assignSelected(_ url: URL) {
        guard let index = channels.firstIndex(where: { $0.id == selectedID }) else { return }
        channels[index].streamURL = url
        playingID = selectedID
    }

    mutating func addChannel(name: String, url: URL) -> String? {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, trimmed.count <= 80 else { return nil }
        let id = UUID().uuidString
        channels.append(GuideChannel(id: id, name: trimmed, now: "No guide data", next: "No guide data", streamURL: url))
        selectedID = id
        playingID = id
        return id
    }

    mutating func appendImported(_ imported: [GuideChannel]) -> Int {
        let available = max(0, 500 - channels.count)
        let accepted = Array(imported.prefix(available))
        channels.append(contentsOf: accepted)
        return accepted.count
    }

    mutating func applyGuide(_ updated: [GuideChannel]) {
        let updates = Dictionary(uniqueKeysWithValues: updated.map { ($0.id, $0) })
        channels = channels.map { updates[$0.id] ?? $0 }
    }

    mutating func stop() {
        playingID = nil
    }
}
