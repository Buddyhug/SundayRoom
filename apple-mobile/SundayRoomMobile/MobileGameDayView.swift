import AVKit
import Combine
import SwiftUI

@MainActor
final class MobilePlaybackController: ObservableObject {
    let player = AVPlayer()
    @Published private(set) var captionLabels: [String] = []

    func play(_ url: URL) {
        player.replaceCurrentItem(with: AVPlayerItem(url: url))
        refreshCaptionOptions()
        player.play()
    }

    func stop() {
        player.pause()
        player.replaceCurrentItem(with: nil)
        captionLabels = []
    }

    func refreshCaptionOptions() {
        guard let group = player.currentItem?.asset.mediaSelectionGroup(forMediaCharacteristic: .legible) else {
            captionLabels = []
            return
        }
        captionLabels = group.options.enumerated().map { index, option in
            option.displayName.isEmpty ? "Caption \(index + 1)" : option.displayName
        }
    }

    func selectCaption(index: Int?) {
        guard let item = player.currentItem,
              let group = item.asset.mediaSelectionGroup(forMediaCharacteristic: .legible) else { return }
        guard let index else {
            item.select(nil, in: group)
            return
        }
        guard group.options.indices.contains(index) else { return }
        item.select(group.options[index], in: group)
    }
}

struct MobileThemePicker: View {
    @Binding var selection: String
    @Environment(\.dismiss) private var dismiss
    @State private var candidate: RoomTheme

    init(selection: Binding<String>) {
        _selection = selection
        _candidate = State(initialValue: RoomTheme.resolve(selection.wrappedValue))
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 12) {
                    ForEach(RoomTheme.catalog) { theme in
                        Button {
                            candidate = theme
                        } label: {
                            HStack(spacing: 12) {
                                Circle().fill(Color(roomHex: theme.primary)).frame(width: 28, height: 28)
                                Circle().fill(Color(roomHex: theme.secondary)).frame(width: 28, height: 28)
                                VStack(alignment: .leading) {
                                    Text(theme.name).font(.headline)
                                    Text(theme.division).font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                if theme == candidate { Image(systemName: "checkmark") }
                            }
                            .padding(12)
                        }
                        .buttonStyle(.bordered)
                    }
                }
                .padding(20)
            }
            .navigationTitle("Team themes")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Apply") {
                        selection = candidate.id
                        dismiss()
                    }
                }
            }
            .background(Color(roomHex: candidate.background).ignoresSafeArea())
            .preferredColorScheme(.dark)
            .tint(Color(roomHex: candidate.accent))
        }
    }
}

struct MobileGameDayView: View {
    @StateObject private var playback = MobilePlaybackController()
    @AppStorage("sundayroom.mobile.theme") private var themeID = "classic"
    @State private var guide = GuideState.sample
    @State private var streamAddress = ""
    @State private var playlistAddress = ""
    @State private var guideAddress = ""
    @State private var showingPlayer = false
    @State private var showingCaptions = false
    @State private var showingThemes = false
    @State private var busyImport = false
    @State private var statusMessage: String?
    @State private var errorMessage: String?

    private var room: RoomTheme { RoomTheme.resolve(themeID) }
    private var accent: Color { Color(roomHex: room.accent) }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    header
                    matchup
                    playerCard
                    guideSection
                    importSection
                    if let statusMessage { Text(statusMessage).foregroundStyle(.green) }
                    if let errorMessage { Text(errorMessage).foregroundStyle(.red) }
                }
                .padding(20)
            }
            .background(Color(roomHex: room.background).ignoresSafeArea())
            .preferredColorScheme(.dark)
            .tint(accent)
            .navigationTitle("Sunday Room")
            .sheet(isPresented: $showingPlayer) {
                expandedPlayer
            }
            .sheet(isPresented: $showingCaptions) {
                captionPicker
            }
            .sheet(isPresented: $showingThemes) {
                MobileThemePicker(selection: $themeID)
            }
            .onReceive(NotificationCenter.default.publisher(for: .sundayRoomVoiceCommand)) { note in
                guard let raw = note.object as? String,
                      let command = SundayRoomVoiceCommand(rawValue: raw) else { return }
                switch command {
                case .openGameDay, .showGuide:
                    showingPlayer = false
                case .pausePlayback:
                    playback.player.pause()
                }
            }
        }
    }

    private var header: some View {
        HStack(alignment: .top) {
            VStack(alignment: .leading, spacing: 4) {
                Text("GAME DAY").font(.caption.bold()).foregroundStyle(accent)
                Text("Your matchup starts here").font(.title.bold())
            }
            Spacer()
            Button("Theme · \(room.name)") { showingThemes = true }
                .buttonStyle(.bordered)
        }
    }

    private var matchup: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Sample matchup").font(.headline)
            HStack(spacing: 12) {
                scoreCard("Your team", score: "124.6", color: Color(roomHex: "#D5FF66"))
                scoreCard("Opponent", score: "119.2", color: Color(roomHex: "#D2BBFF"))
            }
            Text("Scores are labeled sample fixtures until a league connection is approved.")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .padding(16)
        .background(Color(roomHex: room.surface), in: RoundedRectangle(cornerRadius: 16))
    }

    private func scoreCard(_ name: String, score: String, color: Color) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(name).font(.subheadline.bold())
            Text(score).font(.title2.bold())
        }
        .foregroundStyle(color)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(Color(roomHex: room.raised), in: RoundedRectangle(cornerRadius: 12))
    }

    private var playerCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(guide.playingChannel.map { "Watching \($0.name)" } ?? "No channel playing")
                .font(.headline)
            if guide.playingID != nil {
                VideoPlayer(player: playback.player)
                    .frame(height: 220)
                HStack {
                    Button("Expand") { showingPlayer = true }
                        .buttonStyle(.borderedProminent)
                    Button("Captions") {
                        playback.refreshCaptionOptions()
                        showingCaptions = true
                    }
                    Button("Stop") {
                        playback.stop()
                        guide = GuideState(channels: guide.channels, selectedID: guide.selectedID, playingID: nil)
                    }
                    .buttonStyle(.bordered)
                }
            } else {
                Text("Select a guide channel and assign an authorized HTTPS stream.")
                    .foregroundStyle(.secondary)
                    .frame(height: 120, alignment: .center)
            }
        }
        .padding(16)
        .background(Color(roomHex: room.surface), in: RoundedRectangle(cornerRadius: 16))
    }

    private var guideSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("LIVE GUIDE").font(.headline)
            Text("Browsing never retunes. Select a different assigned channel to change playback.")
                .font(.caption)
                .foregroundStyle(.secondary)
            ForEach(guide.channels) { channel in
                Button { select(channel) } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(channel.name).font(.headline)
                            Text("NOW  \(channel.now) · NEXT  \(channel.next)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        if guide.playingID == channel.id { Text("PLAYING").foregroundStyle(accent) }
                        else if guide.selectedID == channel.id { Text("SELECTED").foregroundStyle(.secondary) }
                    }
                    .padding(12)
                }
                .buttonStyle(.bordered)
            }
            HStack {
                TextField("HTTPS stream for selected channel", text: $streamAddress)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                Button("Assign") { assignAndPlay() }
                    .buttonStyle(.borderedProminent)
            }
        }
    }

    private var importSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("IMPORT SOURCES").font(.headline)
            TextField("HTTPS M3U playlist URL", text: $playlistAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            Button(busyImport ? "Importing…" : "Import M3U") { importPlaylist() }
                .disabled(busyImport)
            TextField("HTTPS XMLTV guide URL", text: $guideAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            Button(busyImport ? "Importing…" : "Import XMLTV") { importGuide() }
                .disabled(busyImport)
        }
        .padding(16)
        .background(Color(roomHex: room.surface), in: RoundedRectangle(cornerRadius: 16))
    }

    private var expandedPlayer: some View {
        VStack(spacing: 14) {
            VideoPlayer(player: playback.player)
                .frame(maxWidth: .infinity)
                .aspectRatio(16 / 9, contentMode: .fit)
            HStack {
                Text("MATCHUP").font(.caption.bold()).foregroundStyle(accent)
                Spacer()
                Button("Audio & captions") {
                    playback.refreshCaptionOptions()
                    showingPlayer = false
                    showingCaptions = true
                }
            }
            HStack {
                scoreCard("Your team", score: "124.6", color: Color(roomHex: "#D5FF66"))
                scoreCard("Opponent", score: "119.2", color: Color(roomHex: "#D2BBFF"))
            }
            Button("Back to Game Day") { showingPlayer = false }
                .buttonStyle(.borderedProminent)
        }
        .padding(20)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(Color(roomHex: room.background))
    }

    private var captionPicker: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Audio & captions").font(.title.bold())
            Text("Choices apply to the current AVPlayer item without retuning.")
                .foregroundStyle(.secondary)
            Button("Captions off") {
                playback.selectCaption(index: nil)
                showingCaptions = false
            }
            ForEach(Array(playback.captionLabels.enumerated()), id: \.offset) { index, label in
                Button(label) {
                    playback.selectCaption(index: index)
                    showingCaptions = false
                }
                .buttonStyle(.borderedProminent)
            }
            if playback.captionLabels.isEmpty {
                Text("No provider caption tracks are advertised for this stream.")
                    .foregroundStyle(.secondary)
            }
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(Color(roomHex: room.background))
    }

    private func select(_ channel: GuideChannel) {
        switch guide.select(channel.id) {
        case .tune(let url):
            errorMessage = nil
            playback.play(url)
        case .alreadyPlaying:
            errorMessage = nil
        case .unavailable:
            errorMessage = "Assign an authorized HTTPS stream to \(channel.name) to watch it."
        }
    }

    private func assignAndPlay() {
        guard let url = StreamAddress.url(from: streamAddress) else {
            errorMessage = "Enter a valid HTTPS stream URL without credentials."
            return
        }
        guide.assignSelected(url)
        playback.play(url)
        streamAddress = ""
        errorMessage = nil
    }

    private func importPlaylist() {
        guard let url = StreamAddress.url(from: playlistAddress) else {
            errorMessage = "Enter a valid HTTPS playlist URL without credentials."
            return
        }
        busyImport = true
        Task { @MainActor in
            defer { busyImport = false }
            do {
                let imported = try await MobileRemoteImport.loadM3U(from: url)
                let count = guide.appendImported(imported)
                playlistAddress = ""
                statusMessage = "Imported \(count) channels. Playback was not changed."
            } catch {
                errorMessage = "Playlist import failed; current playback was not changed."
            }
        }
    }

    private func importGuide() {
        guard let url = StreamAddress.url(from: guideAddress) else {
            errorMessage = "Enter a valid HTTPS guide URL without credentials."
            return
        }
        busyImport = true
        Task { @MainActor in
            defer { busyImport = false }
            do {
                let programmes = try await MobileRemoteImport.loadXMLTV(from: url)
                let count = guide.applyGuide(programmes)
                guideAddress = ""
                statusMessage = "Updated guide data for \(count) channels. Playback was not changed."
            } catch {
                errorMessage = "Guide import failed; current playback was not changed."
            }
        }
    }
}
