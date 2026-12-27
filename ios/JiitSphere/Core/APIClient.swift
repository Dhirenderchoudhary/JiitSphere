import Foundation

enum APIError: LocalizedError, Equatable {
    case sessionExpired
    case server(String)
    case offline
    case timeout
    case invalidResponse

    var errorDescription: String? {
        switch self {
        case .sessionExpired: return "Your session has ended. Please sign in again."
        case .server(let message): return message
        case .offline: return "You appear to be offline. Check your connection and try again."
        case .timeout: return "The server is taking too long to respond. It may be waking up, try again in a moment."
        case .invalidResponse: return "The server sent an unexpected response."
        }
    }

    /// 401, or a 404 saying the portal session is gone, both mean the student must sign in again.
    static func classify(status: Int, message: String?) -> APIError? {
        if status == 401 { return .sessionExpired }
        if status == 404, message?.range(of: "portal session not found", options: .caseInsensitive) != nil {
            return .sessionExpired
        }
        if !(200..<300).contains(status) {
            return .server(message?.isEmpty == false ? message! : "Request failed (HTTP \(status)).")
        }
        return nil
    }
}

struct APIClient {
    static let baseURL = URL(string: "https://jiitsphere.onrender.com/api/v1")!
    static let siteURL = URL(string: "https://jiitsphere.com")!

    var session: URLSession = .shared
    var base: URL = APIClient.baseURL
    var timeout: TimeInterval = 60

    private func makeRequest(_ path: String, query: [String: String?], token: String?, method: String, body: Data?) -> URLRequest {
        var comps = URLComponents(url: base.appendingPathComponent(path), resolvingAgainstBaseURL: false)!
        let items = query.compactMap { k, v in v.flatMap { $0.isEmpty ? nil : URLQueryItem(name: k, value: $0) } }
        if !items.isEmpty { comps.queryItems = items.sorted { $0.name < $1.name } }
        var req = URLRequest(url: comps.url!, timeoutInterval: timeout)
        req.httpMethod = method
        if let token { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if let body {
            req.httpBody = body
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        return req
    }

    private func perform(_ req: URLRequest, retries: Int) async throws -> (Data, HTTPURLResponse) {
        var attempt = 0
        while true {
            do {
                let (data, resp) = try await session.data(for: req)
                guard let http = resp as? HTTPURLResponse else { throw APIError.invalidResponse }
                return (data, http)
            } catch let error as URLError {
                if attempt < retries, error.code == .timedOut || error.code == .networkConnectionLost {
                    attempt += 1
                    try? await Task.sleep(nanoseconds: 300_000_000 * UInt64(attempt))
                    continue
                }
                switch error.code {
                case .timedOut: throw APIError.timeout
                case .notConnectedToInternet, .networkConnectionLost, .dataNotAllowed: throw APIError.offline
                case .cancelled: throw CancellationError()
                default: throw APIError.offline
                }
            }
        }
    }

    func json(_ path: String, query: [String: String?] = [:], token: String? = nil,
              method: String = "GET", body: [String: Any]? = nil) async throws -> JSON {
        let root = try await envelope(path, query: query, token: token, method: method, body: body)
        return root["data"].isNull ? root : root["data"]
    }

    /// Returns the whole `{success, data, pagination}` envelope.
    func envelope(_ path: String, query: [String: String?] = [:], token: String? = nil,
              method: String = "GET", body: [String: Any]? = nil) async throws -> JSON {
        let payload = try body.map { try JSONSerialization.data(withJSONObject: $0) }
        let req = makeRequest(path, query: query, token: token, method: method, body: payload)
        let isRead = method == "GET"
        let (data, http) = try await perform(req, retries: isRead ? 1 : 0)
        let root = JSON.parse(data)
        if let error = APIError.classify(status: http.statusCode, message: root["message"].string) { throw error }
        guard !root.isNull else { throw APIError.invalidResponse }
        return root
    }

    func raw(_ path: String, query: [String: String?] = [:], token: String?) async throws -> (Data, String) {
        let req = makeRequest(path, query: query, token: token, method: "GET", body: nil)
        let (data, http) = try await perform(req, retries: 1)
        if (200..<300).contains(http.statusCode) {
            return (data, http.value(forHTTPHeaderField: "Content-Type") ?? "")
        }
        let message = JSON.parse(data)["message"].string
        throw APIError.classify(status: http.statusCode, message: message) ?? APIError.invalidResponse
    }
}
