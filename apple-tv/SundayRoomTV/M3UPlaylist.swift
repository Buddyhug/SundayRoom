import Foundation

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
            defer {
                pendingName = nil
                pendingGuideID = nil
            }
            guard let name = pendingName, !name.isEmpty,
                  let url = StreamAddress.url(from: line) else { continue }
            channels.append(GuideChannel(
                id: UUID().uuidString,
                name: String(name.prefix(80)),
                now: "No guide data",
                next: "No guide data",
                streamURL: url,
                guideID: pendingGuideID
            ))
            if channels.count == maximumChannels { break }
        }
        return channels
    }

    private static func displayName(in line: String) -> String? {
        var quoted = false
        for index in line.indices {
            if line[index] == "\"" { quoted.toggle() }
            if line[index] == "," && !quoted {
                let name = String(line[line.index(after: index)...])
                    .trimmingCharacters(in: .whitespacesAndNewlines)
                return name.isEmpty ? nil : name
            }
        }
        return nil
    }

    private static func attribute(_ key: String, in line: String) -> String? {
        let marker = key + "=\""
        guard let start = line.range(of: marker),
              let end = line[start.upperBound...].firstIndex(of: "\"") else { return nil }
        let value = String(line[start.upperBound..<end])
        return value.isEmpty ? nil : value
    }
}

enum M3UPlaylistLoader {
    private static let maximumBytes = 1_000_000

    static func load(from url: URL) async throws -> [GuideChannel] {
        var request = URLRequest(url: url)
        request.timeoutInterval = 15
        let session = URLSession(configuration: .ephemeral)
        defer { session.invalidateAndCancel() }
        let (bytes, response) = try await session.bytes(for: request, delegate: NoRedirects())
        guard let http = response as? HTTPURLResponse,
              (200...299).contains(http.statusCode),
              response.url?.scheme?.lowercased() == "https" else {
            throw ImportError.unavailable
        }
        var data = Data()
        for try await byte in bytes {
            guard data.count < maximumBytes else { throw ImportError.tooLarge }
            data.append(byte)
        }
        guard let text = String(data: data, encoding: .utf8) else {
            throw ImportError.unavailable
        }
        let channels = M3UPlaylist.parse(text)
        guard !channels.isEmpty else { throw ImportError.noHTTPSChannels }
        return channels
    }

    private enum ImportError: Error {
        case unavailable
        case tooLarge
        case noHTTPSChannels
    }

    private final class NoRedirects: NSObject, URLSessionTaskDelegate {
        func urlSession(
            _ session: URLSession,
            task: URLSessionTask,
            willPerformHTTPRedirection response: HTTPURLResponse,
            newRequest request: URLRequest,
            completionHandler: @escaping (URLRequest?) -> Void
        ) {
            completionHandler(nil)
        }
    }
}
