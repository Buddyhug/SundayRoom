import Foundation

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
        private var currentChannelID: String?
        private var currentStart: Date?
        private var currentStop: Date?
        private var currentTitle = ""
        private var collectingTitle = false

        func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
            guard programmes.count < XMLTVGuide.maximumProgrammes else { return }
            if elementName == "programme" {
                currentChannelID = attributeDict["channel"]?.trimmingCharacters(in: .whitespacesAndNewlines)
                currentStart = Self.date(attributeDict["start"])
                currentStop = Self.date(attributeDict["stop"])
                currentTitle = ""
            } else if elementName == "title", currentChannelID != nil {
                collectingTitle = true
            }
        }

        func parser(_ parser: XMLParser, foundCharacters string: String) {
            guard collectingTitle else { return }
            currentTitle.append(string)
        }

        func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
            if elementName == "title" {
                collectingTitle = false
            } else if elementName == "programme" {
                defer {
                    currentChannelID = nil
                    currentStart = nil
                    currentStop = nil
                    currentTitle = ""
                }
                guard let channelID = currentChannelID,
                      let start = currentStart,
                      let stop = currentStop,
                      stop > start else { return }
                let title = currentTitle.trimmingCharacters(in: .whitespacesAndNewlines)
                guard !title.isEmpty else { return }
                programmes.append(GuideProgramme(channelID: channelID, start: start, stop: stop, title: String(title.prefix(200))))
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

enum XMLTVGuideLoader {
    private static let maximumBytes = 5_000_000

    static func load(from url: URL) async throws -> [GuideProgramme] {
        var request = URLRequest(url: url)
        request.timeoutInterval = 20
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
        let programmes = XMLTVGuide.parse(data)
        guard !programmes.isEmpty else { throw ImportError.noProgrammeData }
        return programmes
    }

    private enum ImportError: Error {
        case unavailable
        case tooLarge
        case noProgrammeData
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
