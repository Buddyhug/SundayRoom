import AppIntents
import Foundation

enum SundayRoomVoiceCommand: String {
    case openGameDay = "open_game_day"
    case pausePlayback = "pause_playback"
    case showGuide = "show_guide"
}

extension Notification.Name {
    static let sundayRoomVoiceCommand = Notification.Name("SundayRoomVoiceCommand")
}

private func postVoiceCommand(_ command: SundayRoomVoiceCommand) {
    NotificationCenter.default.post(
        name: .sundayRoomVoiceCommand,
        object: command.rawValue
    )
}

struct OpenGameDayIntent: AppIntent {
    static let title: LocalizedStringResource = "Open Game Day"
    static let description = IntentDescription("Open Sunday Room Game Day.")
    static let supportedModes: IntentModes = [.foreground(.immediate)]

    func perform() async throws -> some IntentResult {
        postVoiceCommand(.openGameDay)
        return .result()
    }
}

struct PausePlaybackIntent: AppIntent {
    static let title: LocalizedStringResource = "Pause Sunday Room"
    static let description = IntentDescription("Pause the current Sunday Room playback.")
    static let supportedModes: IntentModes = [.foreground(.immediate)]

    func perform() async throws -> some IntentResult {
        postVoiceCommand(.pausePlayback)
        return .result()
    }
}

struct ShowGuideIntent: AppIntent {
    static let title: LocalizedStringResource = "Show Sunday Room Guide"
    static let description = IntentDescription("Show the Sunday Room live guide without changing the current channel.")
    static let supportedModes: IntentModes = [.foreground(.immediate)]

    func perform() async throws -> some IntentResult {
        postVoiceCommand(.showGuide)
        return .result()
    }
}

struct SundayRoomShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        [
            AppShortcut(
                intent: OpenGameDayIntent(),
                phrases: ["Open Game Day in \(.applicationName)"],
                shortTitle: "Open Game Day",
                systemImageName: "sportscourt"
            ),
            AppShortcut(
                intent: PausePlaybackIntent(),
                phrases: ["Pause \(.applicationName)"],
                shortTitle: "Pause Playback",
                systemImageName: "pause.fill"
            ),
            AppShortcut(
                intent: ShowGuideIntent(),
                phrases: ["Show the guide in \(.applicationName)"],
                shortTitle: "Show Guide",
                systemImageName: "list.bullet.rectangle"
            ),
        ]
    }
}
