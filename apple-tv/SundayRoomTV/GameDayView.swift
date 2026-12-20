import AVKit
import Combine
import SwiftUI

@MainActor
final class GameDayPlayer: ObservableObject {
    let player = AVPlayer()
    @Published private(set) var captionLabels: [String] = []
    @Published private(set) var captionsEnabled = false

    func play(_ url: URL) {
        player.replaceCurrentItem(with: AVPlayerItem(url: url))
        refreshCaptionOptions()
        player.play()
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
            captionsEnabled = false
            return
        }
        guard group.options.indices.contains(index) else { return }
        item.select(group.options[index], in: group)
        captionsEnabled = true
    }

    func stop() {
        player.pause()
        player.replaceCurrentItem(with: nil)
    }
}

struct GameDayView: View {
    @StateObject private var playback = GameDayPlayer()
    @AppStorage("sundayroom.theme") private var themeID = "classic"
    @State private var showingThemes = false
    private var room: RoomTheme { RoomTheme.resolve(themeID) }
    private var accent: Color { Color(roomHex: room.accent) }
    @State private var guide = GuideState.sample
    @State private var streamAddress = ""
    @State private var newChannelName = ""
    @State private var playlistAddress = ""
    @State private var guideAddress = ""
    @State private var isImporting = false
    @State private var isImportingGuide = false
    @State private var statusMessage: String?
    @State private var showingPlayer = false
    @State private var showingCaptions = false
    @State private var errorMessage: String?
    @FocusState private var focusedChannelID: String?

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 22) {
                HStack {
                    VStack(alignment: .leading) {
                        Text("GAME DAY").font(.caption).foregroundStyle(accent)
                        Text("Your matchup starts here").font(.largeTitle.bold())
                    }
                    Spacer()
                    Button { showingThemes = true } label: {
                        Label("Team themes", systemImage: "paintpalette")
                    }
                }

                HStack(alignment: .top, spacing: 32) {
                    matchup
                    playerCard
                }

                Text("LIVE GUIDE · SAMPLE SCHEDULE")
                    .font(.headline)
                Text("Move through channels with the remote. Select a channel to tune it. Guide browsing never changes the playing stream.")
                    .foregroundStyle(.secondary)

                ScrollView {
                    VStack(spacing: 12) {
                        ForEach(guide.channels) { channel in
                            Button {
                                select(channel)
                            } label: {
                                HStack(spacing: 24) {
                                    Text(channel.name)
                                        .font(.title3.bold())
                                        .frame(width: 230, alignment: .leading)
                                    VStack(alignment: .leading, spacing: 6) {
                                        Text("NOW  \(channel.now)")
                                        Text("NEXT  \(channel.next)")
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    if guide.playingID == channel.id {
                                        Text("PLAYING").foregroundStyle(accent)
                                    } else if guide.selectedID == channel.id {
                                        Text("SELECTED").foregroundStyle(.secondary)
                                    }
                                }
                                .padding(16)
                            }
                            .buttonStyle(.bordered)
                            .focused($focusedChannelID, equals: channel.id)
                        }
                    }
                }

                HStack(spacing: 16) {
                    TextField("HTTPS stream URL for selected channel", text: $streamAddress)
                        .textContentType(.URL)
                        .autocorrectionDisabled()
                    Button("Assign and watch") {
                        assignAndPlay()
                    }
                    .buttonStyle(.borderedProminent)
                }
                HStack(spacing: 16) {
                    TextField("New channel name", text: $newChannelName)
                    Button("Add channel and watch") {
                        addAndPlay()
                    }
                }
                HStack(spacing: 16) {
                    TextField("HTTPS M3U playlist URL", text: $playlistAddress)
                        .textContentType(.URL)
                        .autocorrectionDisabled()
                    Button(isImporting ? "Importing…" : "Import playlist") {
                        importPlaylist()
                    }
                    .disabled(isImporting)
                }
                HStack(spacing: 16) {
                    TextField("HTTPS XMLTV guide URL", text: $guideAddress)
                        .textContentType(.URL)
                        .autocorrectionDisabled()
                    Button(isImportingGuide ? "Importing…" : "Import guide") {
                        importGuide()
                    }
                    .disabled(isImportingGuide)
                }
                if let statusMessage {
                    Text(statusMessage).foregroundStyle(.green)
                }
                if let errorMessage {
                    Text(errorMessage).foregroundStyle(.red)
                }
            }
            .padding(48)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .background(Color(roomHex: room.background).ignoresSafeArea())
            .preferredColorScheme(.dark)
            .tint(accent)
            .navigationTitle("Sunday Room")
            .fullScreenCover(isPresented: $showingThemes) {
                RoomThemePicker(selection: $themeID)
            }
            .fullScreenCover(isPresented: $showingPlayer, onDismiss: {
                focusedChannelID = guide.selectedID
            }) {
                HStack(alignment: .top, spacing: 28) {
                    VideoPlayer(player: playback.player)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    expandedMatchupSidebar
                        .frame(width: 320)
                }
                .padding(32)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color(roomHex: room.background))
                .overlay(alignment: .bottom) {
                    Button("Back to Game Day") {
                        showingPlayer = false
                    }
                    .padding(.bottom, 24)
                }
                .tint(accent)
                .onExitCommand {
                    showingPlayer = false
                }
            }
            .sheet(isPresented: $showingCaptions) {
                captionPicker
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

    private var matchup: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Sample matchup").font(.headline)
            HStack(spacing: 24) {
                team("Your team", score: "124.6", color: Color(roomHex: "#D5FF66"))
                Text("VS").foregroundStyle(.secondary)
                team("Opponent", score: "119.2", color: Color(roomHex: "#D2BBFF"))
            }
            Text("Scores and guide programs are fixtures.")
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var expandedMatchupSidebar: some View {
        VStack(alignment: .leading, spacing: 18) {
            Text("MATCHUP")
                .font(.caption.bold())
                .foregroundStyle(accent)
            Text("Sunday Room")
                .font(.title2.bold())
            matchupTeam("Your team", score: "124.6", color: Color(roomHex: "#D5FF66"))
            matchupTeam("Opponent", score: "119.2", color: Color(roomHex: "#D2BBFF"))
            Text("Sample scores")
                .font(.caption)
                .foregroundStyle(.secondary)
            Button("Audio & captions") {
                playback.refreshCaptionOptions()
                showingCaptions = true
            }
            .buttonStyle(.borderedProminent)
        }
        .padding(22)
        .frame(maxHeight: .infinity, alignment: .topLeading)
        .background(Color(roomHex: room.surface), in: RoundedRectangle(cornerRadius: 20))
    }

    private func matchupTeam(_ name: String, score: String, color: Color) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(name).font(.headline)
            Text(score).font(.title.bold())
        }
        .foregroundStyle(color)
    }

    private var captionPicker: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Audio & captions")
                .font(.title.bold())
            Text("Caption choices apply to the current AVPlayer item without retuning.")
                .foregroundStyle(.secondary)
            Button("Captions off") {
                playback.selectCaption(index: nil)
                showingCaptions = false
            }
            .buttonStyle(.bordered)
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
        .padding(48)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(Color(roomHex: room.background))
        .tint(accent)
    }

    private var playerCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(guide.playingChannel.map { "Watching \($0.name)" } ?? "No channel playing")
                .font(.headline)
            if guide.playingID != nil && !showingPlayer {
                VideoPlayer(player: playback.player)
                    .frame(height: 230)
                HStack {
                    Button("Expand") { showingPlayer = true }
                    Button("Captions") {
                        playback.refreshCaptionOptions()
                        showingCaptions = true
                    }
                    Button("Stop") {
                        playback.stop()
                        guide.stop()
                    }
                }
            } else {
                Text("Select a channel and assign an authorized HTTPS stream.")
                    .foregroundStyle(.secondary)
                    .frame(height: 230)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func team(_ name: String, score: String, color: Color) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(name).font(.title3)
            Text(score).font(.largeTitle.bold())
        }
        .foregroundStyle(color)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .background(Color(roomHex: room.surface), in: RoundedRectangle(cornerRadius: 20))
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
            errorMessage = "Enter a valid HTTPS stream URL without credentials in the address."
            return
        }
        guide.assignSelected(url)
        errorMessage = nil
        streamAddress = ""
        playback.play(url)
    }

    private func addAndPlay() {
        guard let url = StreamAddress.url(from: streamAddress) else {
            errorMessage = "Enter a valid HTTPS stream URL without credentials in the address."
            return
        }
        guard let id = guide.addChannel(name: newChannelName, url: url) else {
            errorMessage = "Enter a channel name of 1 to 80 characters."
            return
        }
        errorMessage = nil
        streamAddress = ""
        newChannelName = ""
        focusedChannelID = id
        playback.play(url)
    }

    private func importPlaylist() {
        guard let url = StreamAddress.url(from: playlistAddress) else {
            errorMessage = "Enter a valid HTTPS playlist URL without credentials in the address."
            return
        }
        isImporting = true
        statusMessage = nil
        errorMessage = nil
        Task { @MainActor in
            defer { isImporting = false }
            do {
                let channels = try await M3UPlaylistLoader.load(from: url)
                let count = guide.appendImported(channels)
                playlistAddress = ""
                statusMessage = "Imported \(count) HTTPS channels for this session."
            } catch {
                errorMessage = "Playlist import failed. Check the HTTPS address and playlist format."
            }
        }
    }

    private func importGuide() {
        guard let url = StreamAddress.url(from: guideAddress) else {
            errorMessage = "Enter a valid HTTPS guide URL without credentials in the address."
            return
        }
        isImportingGuide = true
        statusMessage = nil
        errorMessage = nil
        Task { @MainActor in
            defer { isImportingGuide = false }
            do {
                let programmes = try await XMLTVGuideLoader.load(from: url)
                let count = guide.applyGuide(programmes)
                guideAddress = ""
                statusMessage = count == 0
                    ? "Guide imported, but no channel IDs matched the session playlist."
                    : "Guide imported for \(count) session channels."
            } catch {
                errorMessage = "Guide import failed. Check the HTTPS address and XMLTV format."
            }
        }
    }
}
