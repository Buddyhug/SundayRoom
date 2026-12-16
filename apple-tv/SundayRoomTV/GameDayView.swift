import AVKit
import SwiftUI

@MainActor
final class GameDayPlayer: ObservableObject {
    let player = AVPlayer()

    func play(_ url: URL) {
        player.replaceCurrentItem(with: AVPlayerItem(url: url))
        player.play()
    }

    func stop() {
        player.pause()
        player.replaceCurrentItem(with: nil)
    }
}

struct GameDayView: View {
    @StateObject private var playback = GameDayPlayer()
    @State private var streamAddress = ""
    @State private var showingPlayer = false
    @State private var errorMessage: String?

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 32) {
                Text("GAME DAY")
                    .font(.caption)
                    .foregroundStyle(.green)

                Text("Your matchup starts here")
                    .font(.largeTitle.bold())

                Text("Sample matchup")
                    .font(.headline)
                HStack(spacing: 40) {
                    team("Your team", score: "124.6", color: .green)
                    Text("VS").font(.title2).foregroundStyle(.secondary)
                    team("Opponent", score: "119.2", color: .purple)
                }

                Text("Scores are sample data. Enter an authorized HTTPS stream to watch live.")
                    .foregroundStyle(.secondary)

                TextField("HTTPS stream URL", text: $streamAddress)
                    .textContentType(.URL)
                    .autocorrectionDisabled()

                Button("Watch live") {
                    startPlayback()
                }
                .buttonStyle(.borderedProminent)

                if let errorMessage {
                    Text(errorMessage)
                        .foregroundStyle(.red)
                }

                Spacer()
            }
            .padding(64)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .background(Color(red: 0.06, green: 0.08, blue: 0.10))
            .navigationTitle("Sunday Room")
            .fullScreenCover(isPresented: $showingPlayer, onDismiss: playback.stop) {
                VStack(spacing: 16) {
                    VideoPlayer(player: playback.player)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    Button("Back to Game Day") {
                        showingPlayer = false
                    }
                    .padding(.bottom, 24)
                }
                .background(.black)
                .onExitCommand {
                    showingPlayer = false
                }
            }
        }
    }

    private func team(_ name: String, score: String, color: Color) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(name).font(.title3)
            Text(score).font(.largeTitle.bold())
        }
        .foregroundStyle(color)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(28)
        .background(color.opacity(0.12), in: RoundedRectangle(cornerRadius: 20))
    }

    private func startPlayback() {
        let trimmed = streamAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let components = URLComponents(string: trimmed),
              components.scheme?.lowercased() == "https",
              let host = components.host, !host.isEmpty,
              components.user == nil, components.password == nil,
              let url = components.url else {
            errorMessage = "Enter a valid HTTPS stream URL without credentials in the address."
            return
        }
        errorMessage = nil
        playback.play(url)
        showingPlayer = true
    }
}
