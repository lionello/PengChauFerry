import CryptoKit
import Foundation

/// Stores validators with the accepted, parsed data so a 304 is usable after an app restart.
final class ConditionalSource<Value: Codable> {
    private struct Snapshot: Codable {
        let etag: String?
        let lastModified: String?
        let digest: Data
        let value: Value
    }

    private let url: URL
    private let file: URL
    private let session: URLSession
    private let parse: (Data) throws -> Value
    private var snapshot: Snapshot?
    private var completions: [(Value?) -> Void] = []

    var cached: Value? { snapshot?.value }

    init(url: URL, file: URL, session: URLSession = .shared, parse: @escaping (Data) throws -> Value) {
        self.url = url
        self.file = file
        self.session = session
        self.parse = parse
        snapshot = (try? Data(contentsOf: file)).flatMap { try? PropertyListDecoder().decode(Snapshot.self, from: $0) }
    }

    // Called by the repositories on the main queue. Overlapping refreshes share one request.
    func refresh(completion: @escaping (Value?) -> Void) {
        completions.append(completion)
        guard completions.count == 1 else { return }

        var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 8)
        let previous = snapshot
        request.setValue(previous?.etag, forHTTPHeaderField: "If-None-Match")
        request.setValue(previous?.lastModified, forHTTPHeaderField: "If-Modified-Since")
        session.dataTask(with: request) { data, response, error in
            var accepted: Snapshot?
            if error == nil, let response = response as? HTTPURLResponse, response.statusCode == 200, let data = data {
                let digest = Data(SHA256.hash(data: data))
                let value = digest == previous?.digest ? previous?.value : (try? self.parse(data))
                if let value = value {
                    let next = Snapshot(etag: response.value(forHTTPHeaderField: "ETag"),
                                        lastModified: response.value(forHTTPHeaderField: "Last-Modified"),
                                        digest: digest, value: value)
                    do {
                        try FileManager.default.createDirectory(at: self.file.deletingLastPathComponent(),
                                                                withIntermediateDirectories: true)
                        try PropertyListEncoder().encode(next).write(to: self.file, options: .atomic)
                    } catch {
                        NSLog("Could not persist ferry source cache: %@", error.localizedDescription)
                    }
                    accepted = next
                }
            }
            // 304, rejected payloads and transport failures leave the last accepted snapshot usable.
            let updated = accepted
            DispatchQueue.main.async {
                if let updated = updated { self.snapshot = updated }
                let callbacks = self.completions
                self.completions.removeAll()
                callbacks.forEach { $0(self.cached) }
            }
        }.resume()
    }

    static func cacheFile(_ name: String) -> URL {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("timetables-v1", isDirectory: true)
            .appendingPathComponent(name + ".plist")
    }
}
