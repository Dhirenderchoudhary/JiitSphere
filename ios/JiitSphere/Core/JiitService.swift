import Foundation

/// Every JiitSphere endpoint the app calls, in one place.
struct JiitService {
    var api: APIClient = APIClient()

    // MARK: Study material

    func browse(branch: String?, year: Int?, semester: Int?, subject: String?) async throws -> BrowseOptions {
        BrowseOptions(try await api.json("materials/filters/browse", query: [
            "branch": branch, "year": year.map(String.init), "semester": semester.map(String.init), "subject": subject,
        ]))
    }

    func materials(filters: MaterialFilters, page: Int) async throws -> MaterialPage {
        let root = try await api.envelope("materials", query: [
            "branch": filters.branch, "year": filters.year.map(String.init), "semester": filters.semester.map(String.init),
            "subject": filters.subject, "resourceType": filters.resourceType,
            "search": filters.search.trimmingCharacters(in: .whitespaces),
            "page": String(page), "limit": "20",
        ])
        return MaterialPage(root["data"].isNull ? root : root["data"], pagination: root["pagination"])
    }

    // MARK: Sign-in

    func demoLogin() async throws -> AuthResult {
        guard let result = AuthResult(try await api.json("auth/demo-login", method: "POST", body: [:])) else { throw APIError.invalidResponse }
        return result
    }

    func redeem(code: String) async throws -> AuthResult {
        guard let result = AuthResult(try await api.json("auth/link-code/redeem", method: "POST", body: ["code": code])) else {
            throw APIError.invalidResponse
        }
        return result
    }

    func portalGoogle(login: [String: Any]) async throws -> AuthResult {
        var payload = login
        payload["tokendate"] = JiitService.browserDateString()
        guard let result = AuthResult(try await api.json("auth/portal-google", method: "POST", body: ["response": payload])) else {
            throw APIError.invalidResponse
        }
        return result
    }

    @discardableResult
    func sdkLogin(token: String, userId: String, relaySessionId: String? = nil) async throws -> Bool {
        var body: [String: Any] = ["userId": userId]
        if let relaySessionId { body["relaySessionId"] = relaySessionId }
        let data = try await api.json("portal/sdk/login", token: token, method: "POST", body: body)
        return data["realData"].bool ?? false
    }

    /// Same shape as JavaScript's Date.toString(), which the portal expects when renewing.
    static func browserDateString(_ date: Date = Date()) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "EEE MMM dd yyyy HH:mm:ss 'GMT'xx"
        let zone = DateFormatter()
        zone.locale = Locale(identifier: "en_US_POSIX")
        zone.dateFormat = "zzzz"
        return "\(f.string(from: date)) (\(zone.string(from: date)))"
    }

    // MARK: Portal

    private func sdk(_ path: String, token: String, query: [String: String?] = [:], refresh: Bool) async throws -> JSON {
        var q = query
        if refresh { q["refresh"] = "1" }
        return try await api.json("portal/sdk/\(path)", query: q, token: token)
    }

    func session(token: String) async throws -> PortalSession {
        PortalSession(try await sdk("session", token: token, refresh: false))
    }

    func attendance(token: String, semester: String, refresh: Bool) async throws -> [AttendanceRow] {
        try await sdk("attendance", token: token, query: ["semester": semester], refresh: refresh)["studentattendancelist"].array.map(AttendanceRow.init)
    }

    func attendanceCounts(token: String, semester: String) async throws -> [String: (attended: Int, total: Int)] {
        let counts = try await sdk("attendance/counts", token: token, query: ["semester": semester], refresh: false)["counts"].object
        return counts.reduce(into: [:]) { out, pair in
            if let a = pair.value["attended"].int, let t = pair.value["total"].int, t > 0 { out[pair.key] = (a, t) }
        }
    }

    func dailyAttendance(token: String, semester: String, subject: String, refresh: Bool) async throws -> [AttendanceDay] {
        try await sdk("attendance/subject", token: token, query: ["semester": semester, "subject": subject], refresh: refresh)["studentAttdsummarylist"].array.map(AttendanceDay.init)
    }

    func profile(token: String, refresh: Bool) async throws -> Profile {
        Profile(try await sdk("profile", token: token, refresh: refresh))
    }

    func profilePhoto(token: String, source: String) async throws -> Data {
        if source.hasPrefix("/") {
            let (data, _) = try await URLSession.shared.data(from: APIClient.siteURL.appendingPathComponent(source))
            return data
        }
        let (data, type) = try await api.raw("portal/sdk/profile/photo", query: ["source": source], token: token)
        guard type.lowercased().hasPrefix("image/"), !data.isEmpty else { throw APIError.invalidResponse }
        return data
    }

    func grades(token: String, refresh: Bool) async throws -> Grades {
        Grades(try await sdk("grades", token: token, refresh: refresh))
    }

    func marksData(token: String, semester: Semester, refresh: Bool) async throws -> MarksData {
        MarksData(try await sdk("marks/data", token: token, query: ["registration_id": semester.id, "registration_code": semester.code], refresh: refresh))
    }

    func marksPDF(token: String, semester: Semester) async throws -> Data {
        let (data, type) = try await api.raw("portal/sdk/marks/download", query: ["registration_id": semester.id, "registration_code": semester.code], token: token)
        guard type.lowercased().contains("pdf") || data.starts(with: Array("%PDF-".utf8)) else { throw APIError.server("The portal returned an invalid PDF.") }
        return data
    }

    func exams(token: String, refresh: Bool) async throws -> [Exam] {
        try await sdk("exams", token: token, refresh: refresh).array.map(Exam.init)
    }

    func subjects(token: String, semester: String, refresh: Bool) async throws -> SubjectsInfo {
        SubjectsInfo(try await sdk("subjects", token: token, query: ["semester": semester], refresh: refresh))
    }

    func fees(token: String, refresh: Bool) async throws -> [Fee] {
        try await sdk("fees", token: token, refresh: refresh).array.map(Fee.init)
    }
}

struct MaterialFilters: Equatable {
    var branch: String?
    var year: Int?
    var semester: Int?
    var subject: String?
    var resourceType: String?
    var search = ""

    var isEmpty: Bool { branch == nil && year == nil && semester == nil && subject == nil && resourceType == nil && search.isEmpty }
}
