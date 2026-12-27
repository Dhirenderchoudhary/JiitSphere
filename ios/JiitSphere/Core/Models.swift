import Foundation

struct Material: Identifiable, Hashable {
    let id: String
    let title: String
    let description: String
    let branch: String
    let year: Int?
    let semester: Int?
    let subject: String
    let resourceType: String
    let fileType: String
    let fileSizeBytes: Double?
    let fileURL: URL?

    init(_ j: JSON) {
        id = j["_id"].string ?? UUID().uuidString
        title = j["title"].string ?? "Untitled"
        description = j["description"].string ?? ""
        branch = j["branch"].string ?? ""
        year = j["year"].int
        semester = j["semester"].int
        subject = j["subject"].string ?? ""
        resourceType = j["resourceType"].string ?? ""
        fileType = (j["fileType"].string ?? "").lowercased()
        fileSizeBytes = j["fileSizeBytes"].double
        fileURL = Material.url(from: j["fileUrl"].string)
    }

    private static func url(from raw: String?) -> URL? {
        guard let raw, !raw.isEmpty else { return nil }
        if let url = URL(string: raw) { return url }
        return raw.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed).flatMap(URL.init(string:))
    }

    var sizeLabel: String? {
        guard let bytes = fileSizeBytes, bytes > 0 else { return nil }
        return ByteCountFormatter.string(fromByteCount: Int64(bytes), countStyle: .file)
    }
}

struct MaterialPage {
    let items: [Material]
    let page: Int
    let totalPages: Int
    let total: Int

    init(_ data: JSON, pagination: JSON) {
        items = data.array.map(Material.init)
        page = pagination["page"].int ?? 1
        totalPages = pagination["totalPages"].int ?? 1
        total = pagination["total"].int ?? items.count
    }
}

struct BrowseOptions: Equatable {
    var branches: [String] = []
    var years: [Int] = []
    var semesters: [Int] = []
    var subjects: [String] = []
    var resourceTypes: [String] = []
    var resourceTypeCounts: [String: Int] = [:]

    init() {}

    init(_ j: JSON) {
        branches = j["branches"].array.compactMap { $0.string }
        years = j["years"].array.compactMap { $0.int }
        semesters = j["semesters"].array.compactMap { $0.int }
        subjects = j["subjects"].array.compactMap { $0.string }
        resourceTypes = j["resourceTypes"].array.compactMap { $0.string }
        resourceTypeCounts = j["resourceTypeCounts"].object.compactMapValues { $0.int }
    }
}

struct AuthUser: Equatable {
    let userId: String
    let name: String
    let isDemo: Bool

    init(_ j: JSON) {
        userId = j["userId"].string ?? ""
        name = j["name"].string ?? "Student"
        isDemo = j["demo"].bool ?? false
    }
}

struct AuthResult {
    let token: String
    let user: AuthUser
    let relaySessionId: String?

    init?(_ data: JSON) {
        guard let token = data["token"].string, !token.isEmpty else { return nil }
        self.token = token
        user = AuthUser(data["user"])
        relaySessionId = data["relaySessionId"].string
    }
}

extension Array where Element == Semester {
    var newestFirst: [Semester] { sorted { ($0.number ?? 0) > ($1.number ?? 0) } }
}

struct Semester: Identifiable, Hashable {
    let id: String
    let code: String
    let number: Int?

    init(_ j: JSON) {
        id = j["registration_id"].string ?? ""
        code = j["registration_code"].string ?? j["registration_id"].string ?? ""
        number = j["stynumber"].int
    }
}

struct PortalSession {
    let mode: String
    let realData: Bool
    let userId: String
    let semesters: [Semester]

    init(_ j: JSON) {
        mode = j["mode"].string ?? ""
        realData = j["realData"].bool ?? false
        userId = j["userId"].string ?? ""
        semesters = j["semesters"].array.map(Semester.init).filter { !$0.id.isEmpty }.newestFirst
    }
}

struct AttendanceRow: Identifiable, Hashable {
    let code: String
    let name: String
    let percent: Double
    let attended: Int?
    let total: Int?
    let canMiss: Int
    let needAttend: Int

    var id: String { code.isEmpty ? name : code }

    init(_ j: JSON) {
        code = j["subjectcode"].string ?? ""
        name = j["subjectdesc"].string ?? code
        percent = j["LTpercantage"].double ?? 0
        attended = j["attendedclasses"].int
        total = j["totalclasses"].int
        canMiss = j["canmissclasses"].int ?? 0
        needAttend = j["needattendclasses"].int ?? 0
    }

    func withCounts(attended: Int, total: Int) -> AttendanceRow {
        AttendanceRow(code: code, name: name, percent: percent, attended: attended, total: total, canMiss: canMiss, needAttend: needAttend)
    }

    private init(code: String, name: String, percent: Double, attended: Int?, total: Int?, canMiss: Int, needAttend: Int) {
        self.code = code; self.name = name; self.percent = percent
        self.attended = attended; self.total = total; self.canMiss = canMiss; self.needAttend = needAttend
    }
}

struct AttendanceDay: Identifiable, Hashable {
    let id = UUID()
    let date: String
    let present: Bool
    let topic: String

    init(_ j: JSON) {
        date = j["datetime"].string ?? ""
        present = (j["present"].string ?? "").lowercased() == "present"
        topic = j["topic"].string ?? ""
    }
}

struct Profile {
    let fields: [String: String]
    var name: String { fields["studentname"] ?? "Student" }
    var photoSource: String? { fields["studentphoto"].flatMap { $0.isEmpty ? nil : $0 } }

    init(_ j: JSON) {
        fields = j.object.compactMapValues { $0.string }.filter { !$0.value.isEmpty }
    }

    func value(_ key: String) -> String? { fields[key] }
}

struct GradeSummary: Identifiable {
    let id: String
    let code: String
    let sgpa: Double?
    let cgpa: Double?
    let credits: Double?

    init(_ j: JSON) {
        id = j["registration_id"].string ?? ""
        code = j["registration_code"].string ?? id
        sgpa = j["sgpa"].double
        cgpa = j["cgpa"].double
        credits = j["credits"].double
    }
}

struct GradeRow: Identifiable {
    let id: String
    let code: String
    let name: String
    let credit: Double?
    let grade: String
    let obtained: Double?
    let total: Double?

    init(_ j: JSON) {
        code = j["subjectcode"].string ?? ""
        id = j["subjectid"].string ?? code
        name = j["subjectdesc"].string ?? code
        credit = j["credit"].double
        grade = j["grade"].string ?? "-"
        obtained = j["marksobtained"].double
        total = j["totalmarks"].double
    }
}

struct Grades {
    let semesters: [Semester]
    let summaries: [GradeSummary]
    let cards: [String: [GradeRow]]

    init(_ j: JSON) {
        semesters = j["semesters"].array.map(Semester.init).newestFirst
        summaries = j["summaries"].array.map(GradeSummary.init)
        cards = j["gradeCards"].object.mapValues { $0.array.map(GradeRow.init) }
    }
}

struct MarksCourse: Identifiable {
    let id: String
    let name: String
    let obtained: Double?
    let full: Double?
    let exams: [(name: String, obtained: Double?, total: Double?)]
}

struct MarksData {
    let courses: [MarksCourse]

    init(_ j: JSON) {
        let order = j["exams"].array.compactMap { $0.string }
        courses = j["courses"].array.map { c in
            let map = c["exams"].object
            let names = order.isEmpty ? map.keys.sorted() : order
            let rows = names.compactMap { name -> (String, Double?, Double?)? in
                guard let e = map[name] else { return nil }
                return (name, e["obtainedWeightage"].double, e["totalWeightage"].double)
            }
            return MarksCourse(
                id: c["code"].string ?? UUID().uuidString,
                name: c["name"].string ?? "",
                obtained: c["totalObtained"].double,
                full: c["totalFull"].double,
                exams: rows
            )
        }
    }
}

struct Exam: Identifiable {
    let id = UUID()
    let subject: String
    let date: String
    let slot: String
    let time: String
    let room: String
    let seat: String
    let semesterCode: String

    var timestamp: Date? { ExamDate.parse(date) }

    init(_ j: JSON) {
        subject = j["subject"].string ?? ""
        date = j["date"].string ?? ""
        slot = j["slot"].string ?? ""
        time = j["time"].string ?? ""
        room = j["room"].string ?? ""
        seat = j["seat_number"].string ?? ""
        semesterCode = j["registration_code"].string ?? ""
    }
}

struct SubjectDetail: Identifiable {
    let id: String
    let code: String
    let name: String
    let credits: Double?
    let component: String
    let faculty: String

    init(_ j: JSON) {
        code = j["subjectcode"].string ?? ""
        id = j["subjectid"].string ?? code
        name = j["subjectdesc"].string ?? code
        credits = j["credits"].double
        component = j["component"].string ?? ""
        faculty = j["faculty"].string ?? ""
    }
}

struct SubjectsInfo {
    let registered: [String]
    let details: [SubjectDetail]

    init(_ j: JSON) {
        registered = j["registered"].array.compactMap { $0.string }
        details = j["details"].array.map(SubjectDetail.init)
    }
}

struct Fee: Identifiable {
    let id: String
    let semesterLabel: String
    let code: String
    let totalDemand: Double
    let paid: Double
    let due: Double
    let fine: Double
    let paymentDate: String
    let rawStatus: String

    var status: FeeStatus { FeeStatus.derive(totalDemand: totalDemand, paid: paid, due: due, rawStatus: rawStatus) }

    init(_ j: JSON) {
        id = j["registration_id"].string ?? UUID().uuidString
        code = j["registration_code"].string ?? ""
        semesterLabel = j["semester_label"].string ?? code
        totalDemand = j["total_demand"].double ?? 0
        paid = j["paid_amount"].double ?? 0
        due = j["due_amount"].double ?? 0
        fine = j["fine_amount"].double ?? 0
        paymentDate = j["payment_date"].string ?? ""
        rawStatus = j["status"].string ?? ""
    }
}
