import XCTest
import JavaScriptCore
@testable import JiitSphere

final class LogicTests: XCTestCase {
    func fixture(_ name: String) throws -> JSON {
        let url = try XCTUnwrap(Bundle(for: Self.self).url(forResource: name, withExtension: "json"))
        let root = JSON.parse(try Data(contentsOf: url))
        return root["data"].isNull ? root : root["data"]
    }

    func testAttendanceCanMiss() {
        XCTAssertEqual(AttendanceMath.guidance(attended: 90, total: 100, target: 75), .canMiss(20))
    }

    func testAttendanceNeedAttend() {
        XCTAssertEqual(AttendanceMath.guidance(attended: 60, total: 100, target: 75), .needAttend(60))
    }

    func testAttendanceFullTarget() {
        XCTAssertEqual(AttendanceMath.guidance(attended: 9, total: 10, target: 100), .needAttend(1))
        XCTAssertEqual(AttendanceMath.guidance(attended: 10, total: 10, target: 100), .canMiss(0))
        XCTAssertNil(AttendanceMath.guidance(attended: 0, total: 0, target: 75))
    }

    func testFeeStatus() {
        XCTAssertEqual(FeeStatus.derive(totalDemand: 100, paid: 100, due: 0, rawStatus: ""), .paid)
        XCTAssertEqual(FeeStatus.derive(totalDemand: 100, paid: 40, due: 60, rawStatus: ""), .partial)
        XCTAssertEqual(FeeStatus.derive(totalDemand: 100, paid: 0, due: 100, rawStatus: ""), .unpaid)
        XCTAssertEqual(FeeStatus.derive(totalDemand: 0, paid: 0, due: 0, rawStatus: "Cleared"), .paid)
        XCTAssertEqual(FeeStatus.derive(totalDemand: 0, paid: 0, due: 0, rawStatus: ""), .unknown)
    }

    func testExamDateFormats() throws {
        let cal = Calendar(identifier: .gregorian)
        let d = try XCTUnwrap(ExamDate.parse("05/12/2025"))
        XCTAssertEqual(cal.dateComponents([.year, .month, .day], from: d), DateComponents(year: 2025, month: 12, day: 5))
        XCTAssertEqual(cal.component(.year, from: try XCTUnwrap(ExamDate.parse("5-1-26"))), 2026)
        XCTAssertEqual(cal.component(.month, from: try XCTUnwrap(ExamDate.parse("2025-03-09"))), 3)
        XCTAssertEqual(try XCTUnwrap(ExamDate.parse("1700000000")).timeIntervalSince1970, 1_700_000_000)
        XCTAssertNil(ExamDate.parse(""))
    }

    func testLinkCode() {
        XCTAssertEqual(LinkCode.normalize("abcd-2345"), "ABCD2345")
        XCTAssertEqual(LinkCode.normalize("ab0o1icd2345xyz"), "ABCD2345")
        XCTAssertTrue(LinkCode.isComplete("abcd2345"))
        XCTAssertFalse(LinkCode.isComplete("abc"))
        XCTAssertEqual(LinkCode.extract(from: "https://jiitsphere.com/link?code=abcd2345"), "ABCD2345")
    }

    func testSessionExpiryClassification() {
        XCTAssertEqual(APIError.classify(status: 401, message: nil), .sessionExpired)
        XCTAssertEqual(APIError.classify(status: 404, message: "Portal session not found"), .sessionExpired)
        XCTAssertEqual(APIError.classify(status: 404, message: "Material not found"), .server("Material not found"))
        XCTAssertNil(APIError.classify(status: 200, message: nil))
    }

    func testDecodesAttendanceFixture() throws {
        let rows = try fixture("att")["studentattendancelist"].array.map(AttendanceRow.init)
        XCTAssertFalse(rows.isEmpty)
        XCTAssertFalse(rows[0].code.isEmpty)
        XCTAssertGreaterThan(rows[0].percent, 0)
    }

    func testDecodesPortalFixtures() throws {
        XCTAssertFalse(try fixture("exams").array.map(Exam.init).isEmpty)
        XCTAssertFalse(try fixture("fees").array.map(Fee.init).isEmpty)
        XCTAssertFalse(Grades(try fixture("grades")).cards.isEmpty)
        XCTAssertEqual(Profile(try fixture("profile")).name, "Dhirender Choudhary")
        XCTAssertFalse(SubjectsInfo(try fixture("subjects")).details.isEmpty)
        XCTAssertFalse(MarksData(try fixture("marks_data")).courses.isEmpty)
        XCTAssertEqual(PortalSession(try fixture("session")).semesters.first?.number, 5)
    }

    func testDecodesMaterialsFixture() throws {
        let root = JSON.parse(try Data(contentsOf: try XCTUnwrap(Bundle(for: Self.self).url(forResource: "materials", withExtension: "json"))))
        let page = MaterialPage(root["data"], pagination: root["pagination"])
        XCTAssertFalse(page.items.isEmpty)
        XCTAssertNotNil(page.items[0].fileURL)
        XCTAssertGreaterThan(page.totalPages, 1)
    }

    func testLoginCaptureExtractor() throws {
        let ctx = try XCTUnwrap(JSContext())
        ctx.evaluateScript(LoginCapture.extractorSource)
        let google = #"{"status":{"responseStatus":"Success"},"response":{"token":"t","value":"v"}}"#
        let password = #"{"status":{"responseStatus":"Success"},"response":{"regdata":{"token":"t","institutelist":[{"value":"JIIT","label":"J"}]}}}"#
        let failed = #"{"status":{"responseStatus":"Failure"},"response":{"token":"t","value":"v"}}"#
        func run(_ s: String) -> [String: Any]? {
            ctx.setObject(s, forKeyedSubscript: "raw" as NSString)
            return ctx.evaluateScript("loginFrom(raw)").toObject() as? [String: Any]
        }
        XCTAssertEqual(run(google)?["value"] as? String, "v")
        XCTAssertEqual(run(password)?["value"] as? String, "JIIT")
        XCTAssertNil(run(failed))
        XCTAssertNil(run("not json"))
    }

    func testLoginCaptureAllowlist() {
        XCTAssertTrue(LoginCapture.isAllowed(host: "webportal.jiit.ac.in"))
        XCTAssertTrue(LoginCapture.isAllowed(host: "accounts.google.com"))
        XCTAssertFalse(LoginCapture.isAllowed(host: "evil.com"))
        XCTAssertFalse(LoginCapture.isAllowed(host: "webportal.jiit.ac.in.evil.com"))
    }

    func testAuthStateRoundTrip() async {
        let store = MemoryStore()
        await MainActor.run {
            let auth = AuthState(store: store)
            XCTAssertNil(auth.login)
            auth.signIn(token: "t", userId: "u", isDemo: true)
            XCTAssertEqual(AuthState(store: store).login, SavedLogin(token: "t", userId: "u", isDemo: true))
            auth.signOut()
            XCTAssertNil(AuthState(store: store).login)
        }
    }
}
