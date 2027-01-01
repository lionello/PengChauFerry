import XCTest
@testable import PengChauFerry

final class ConditionalSourceTest: XCTestCase {
    private final class TestProtocol: URLProtocol {
        static var reply: ((URLRequest) -> (Int, [String: String], Data))?

        override class func canInit(with request: URLRequest) -> Bool { true }
        override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

        override func startLoading() {
            let (status, headers, data) = Self.reply!(request)
            let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: headers)!
            client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
            if !data.isEmpty { client?.urlProtocol(self, didLoad: data) }
            client?.urlProtocolDidFinishLoading(self)
        }

        override func stopLoading() {}
    }

    func testValidatorsAndLastGoodSnapshot() throws {
        let base = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let file = base.appendingPathComponent("source.plist")
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [TestProtocol.self]
        let session = URLSession(configuration: configuration)
        defer {
            session.invalidateAndCancel()
            TestProtocol.reply = nil
            try? FileManager.default.removeItem(at: base)
        }
        let url = URL(string: "https://example.test/timetable")!
        let etag = "W/\"initial\""
        let modified = "Mon, 20 Apr 2026 07:48:44 GMT"
        let body = Data("valid".utf8)
        let source = ConditionalSource(url: url, file: file, session: session) { _ in ["cached"] }
        TestProtocol.reply = { request in
            XCTAssertNil(request.value(forHTTPHeaderField: "If-None-Match"))
            return (200, ["ETag": etag, "Last-Modified": modified], body)
        }
        func check(_ source: ConditionalSource<[String]>) {
            let finished = expectation(description: "fetch completed")
            source.refresh { value in
                XCTAssertEqual(value, ["cached"])
                finished.fulfill()
            }
            wait(for: [finished], timeout: 3)
        }
        check(source)

        let restored = ConditionalSource<[String]>(url: url, file: file, session: session) { data in
            XCTAssertNotEqual(data, body, "An unchanged body should not be parsed")
            throw ApiError.NoData
        }
        XCTAssertEqual(restored.cached, ["cached"])
        TestProtocol.reply = { request in
            XCTAssertEqual(request.value(forHTTPHeaderField: "If-None-Match"), etag)
            XCTAssertEqual(request.value(forHTTPHeaderField: "If-Modified-Since"), modified)
            return (304, [:], Data())
        }
        check(restored)
        TestProtocol.reply = { _ in (200, ["ETag": "\"new\""], body) }
        check(restored)
        TestProtocol.reply = { request in
            XCTAssertEqual(request.value(forHTTPHeaderField: "If-None-Match"), "\"new\"")
            return (200, ["ETag": "\"bad\""], Data("invalid".utf8))
        }
        check(restored)
        TestProtocol.reply = { request in
            XCTAssertEqual(request.value(forHTTPHeaderField: "If-None-Match"), "\"new\"")
            return (503, [:], Data())
        }
        check(restored)
    }

    func testWeekendTimetableUsesQuotedDaysAndNotes() throws {
        let schedule = ["Direction,Service Date,Service Hour,Remark"] +
            ["Discovery Bay to Mui Wo", "Mui Wo to Discovery Bay"].flatMap { direction in
                (1...8).map { hour in
                    "\(direction),\"Saturdays, Sundays and public holidays\",\(hour):15 a.m.,\(hour == 1 ? "1" : "")"
                }
            }
        let csv = "\u{FEFF}" + schedule.joined(separator: "\r\n")
        let ferries = try TransportDepartmentTimetable.discoveryMuiWo.parse(Data(csv.utf8))
        XCTAssertEqual(ferries.count, 30)
        XCTAssertEqual(ferries.filter { $0.time.secs == 4500 }.map { $0.days }, [.Saturday, .Saturday])
        XCTAssertThrowsError(try TransportDepartmentTimetable.discoveryMuiWo.parse(Data("not CSV".utf8)))
    }
}
