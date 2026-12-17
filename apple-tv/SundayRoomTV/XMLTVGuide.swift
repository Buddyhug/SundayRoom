import Foundation

enum XMLTVGuideParser {
    static let maximumChannels = 500
    static let maximumProgrammes = 2_000

    static func apply(_ text: String, to channels: [GuideChannel]) -> [GuideChannel] {
        let delegate = Delegate()
        let parser = XMLParser(data: Data(text.utf8))
        parser.delegate = delegate
        guard parser.parse() else { return channels }

        return channels.map { channel in
            let key = channel.guideID ?? channel.id
            guard let programmes = delegate.programmes[key], !programmes.isEmpty else { return channel }
            return GuideChannel(
                id: channel.id,
                name: channel.name,
                now: programmes[0],
                next: programmes.dropFirst().first ?? "No upcoming guide data",
                streamURL: channel.streamURL,
                guideID: channel.guideID
            )
        }
    }

    private final class Delegate: NSObject, XMLParserDelegate {
        var programmes: [String: [String]] = [:]
        private var currentElement = ""
        private var currentChannelID: String?
        private var currentProgrammeTitle: String?
        private var elementText = ""
        private var programmeCount = 0

        func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
            currentElement = elementName
            elementText = ""
            if elementName == "programme" {
                guard programmeCount < XMLTVGuideParser.maximumProgrammes else { parser.abortParsing(); return }
                programmeCount += 1
                currentChannelID = attributeDict["channel"]?.trimmingCharacters(in: .whitespacesAndNewlines)
                currentProgrammeTitle = nil
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            guard elementText.count <= 256 else { return }
            elementText.append(contentsOf: string)
        }

        func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
            let text = elementText.trimmingCharacters(in: .whitespacesAndNewlines)
            if elementName == "title", currentProgrammeTitle == nil, !text.isEmpty, text.count <= 256 {
                currentProgrammeTitle = text
            }
            if elementName == "programme" {
                if let channelID = currentChannelID,
                   let title = currentProgrammeTitle,
                   !channelID.isEmpty,
                   programmes[channelID, default: []].count < 3 {
                    programmes[channelID, default: []].append(title)
                }
                currentChannelID = nil
                currentProgrammeTitle = nil
            }
            currentElement = ""
            elementText = ""
        }
    }
}

enum XMLTVGuideLoader {
    private static let maximumBytes = 1_000_000

    static func load(from url: URL, applyingTo channels: [GuideChannel]) async throws -> [GuideChannel] {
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
        guard let text = String(data: data, encoding: .utf8) else { throw ImportError.unavailable }
        let updated = XMLTVGuideParser.apply(text, to: channels)
        guard updated.contains(where: { $0.now != "No guide data" }) else { throw ImportError.noGuideData }
        return updated
    }

    private enum ImportError: Error {
        case unavailable
        case tooLarge
        case noGuideData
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
