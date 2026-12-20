import Foundation

enum StreamAddress {
    static func url(from input: String) -> URL? {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let parts = URLComponents(string: trimmed),
              parts.scheme?.lowercased() == "https",
              let host = parts.host, !host.isEmpty,
              parts.user == nil, parts.password == nil,
              let url = parts.url else { return nil }
        return url
    }
}

struct GuideChannel: Identifiable, Equatable {
    let id: String
    let name: String
    var now: String
    var next: String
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

    var selectedChannel: GuideChannel? { channels.first { $0.id == selectedID } }
    var playingChannel: GuideChannel? { channels.first { $0.id == playingID } }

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

    mutating func appendImported(_ imported: [GuideChannel]) -> Int {
        let accepted = Array(imported.prefix(max(0, 200 - channels.count)))
        channels.append(contentsOf: accepted)
        return accepted.count
    }

    mutating func applyGuide(_ programmes: [GuideProgramme], at date: Date = Date()) -> Int {
        var updated = 0
        for index in channels.indices {
            guard let guideID = channels[index].guideID else { continue }
            let matching = programmes.filter { $0.channelID == guideID }.sorted { $0.start < $1.start }
            guard !matching.isEmpty else { continue }
            channels[index].now = matching.first { $0.start <= date && date < $0.stop }?.title ?? "No programme now"
            channels[index].next = matching.first { $0.start > date }?.title ?? "No upcoming programme"
            updated += 1
        }
        return updated
    }
}

enum M3UPlaylist {
    static let maximumChannels = 200

    static func parse(_ text: String) -> [GuideChannel] {
        var channels: [GuideChannel] = []
        var pendingName: String?
        var pendingGuideID: String?
        for rawLine in text.components(separatedBy: .newlines) {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line.hasPrefix("#EXTINF:") {
                pendingName = displayName(in: line)
                pendingGuideID = attribute("tvg-id", in: line)
                continue
            }
            if line.hasPrefix("#") || line.isEmpty { continue }
            defer { pendingName = nil; pendingGuideID = nil }
            guard let name = pendingName, !name.isEmpty, let url = StreamAddress.url(from: line) else { continue }
            channels.append(GuideChannel(id: UUID().uuidString, name: String(name.prefix(80)), now: "No guide data", next: "No guide data", streamURL: url, guideID: pendingGuideID))
            if channels.count == maximumChannels { break }
        }
        return channels
    }

    private static func displayName(in line: String) -> String? {
        var quoted = false
        for index in line.indices {
            if line[index] == "\"" { quoted.toggle() }
            if line[index] == "," && !quoted {
                let name = String(line[line.index(after: index)...]).trimmingCharacters(in: .whitespacesAndNewlines)
                return name.isEmpty ? nil : name
            }
        }
        return nil
    }

    private static func attribute(_ key: String, in line: String) -> String? {
        let marker = key + "=\""
        guard let start = line.range(of: marker), let end = line[start.upperBound...].firstIndex(of: "\"") else { return nil }
        let value = String(line[start.upperBound..<end])
        return value.isEmpty ? nil : value
    }
}

struct GuideProgramme: Equatable {
    let channelID: String
    let start: Date
    let stop: Date
    let title: String
}

enum XMLTVGuide {
    static let maximumProgrammes = 10_000

    static func parse(_ data: Data) -> [GuideProgramme] {
        let delegate = Parser()
        let parser = XMLParser(data: data)
        parser.delegate = delegate
        parser.shouldResolveExternalEntities = false
        guard parser.parse() else { return [] }
        return delegate.programmes
    }

    private final class Parser: NSObject, XMLParserDelegate {
        var programmes: [GuideProgramme] = []
        private var channelID: String?
        private var start: Date?
        private var stop: Date?
        private var title = ""
        private var collectingTitle = false

        func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String] = [:]) {
            guard programmes.count < XMLTVGuide.maximumProgrammes else { return }
            if elementName == "programme" {
                channelID = attributes["channel"]?.trimmingCharacters(in: .whitespacesAndNewlines)
                start = Self.date(attributes["start"])
                stop = Self.date(attributes["stop"])
                title = ""
            } else if elementName == "title", channelID != nil {
                collectingTitle = true
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            if collectingTitle { title.append(string) }
        }

        func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName: String?) {
            if elementName == "title" {
                collectingTitle = false
            } else if elementName == "programme" {
                defer { channelID = nil; start = nil; stop = nil; title = "" }
                guard let channelID, let start, let stop, stop > start else { return }
                let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !cleanTitle.isEmpty else { return }
                programmes.append(GuideProgramme(channelID: channelID, start: start, stop: stop, title: String(cleanTitle.prefix(200))))
            }
        }

        private static func date(_ value: String?) -> Date? {
            guard let value else { return nil }
            let formatter = DateFormatter()
            formatter.locale = Locale(identifier: "en_US_POSIX")
            for format in ["yyyyMMddHHmmss Z", "yyyyMMddHHmmssZ", "yyyyMMddHHmmss"] {
                formatter.dateFormat = format
                if let date = formatter.date(from: value) { return date }
            }
            return nil
        }
    }
}

enum MobileImportError: Error {
    case unavailable
    case tooLarge
    case empty
}

enum MobileRemoteImport {
    static func loadM3U(from url: URL) async throws -> [GuideChannel] {
        let data = try await load(url: url, maximumBytes: 1_000_000)
        let channels = M3UPlaylist.parse(String(decoding: data, as: UTF8.self))
        guard !channels.isEmpty else { throw MobileImportError.empty }
        return channels
    }

    static func loadXMLTV(from url: URL) async throws -> [GuideProgramme] {
        let programmes = XMLTVGuide.parse(try await load(url: url, maximumBytes: 5_000_000))
        guard !programmes.isEmpty else { throw MobileImportError.empty }
        return programmes
    }

    private static func load(url: URL, maximumBytes: Int) async throws -> Data {
        guard url.scheme?.lowercased() == "https", url.user == nil, url.password == nil else { throw MobileImportError.unavailable }
        var request = URLRequest(url: url)
        request.timeoutInterval = 20
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode), data.count <= maximumBytes else {
            throw data.count > maximumBytes ? MobileImportError.tooLarge : MobileImportError.unavailable
        }
        return data
    }
}
