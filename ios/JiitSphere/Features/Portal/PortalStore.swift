import Foundation

@MainActor
final class PortalStore: ObservableObject {
    let auth: AuthState
    let service: JiitService

    @Published var semesters: [Semester] = []
    @Published var selectedSemester: Semester?
    @Published var target: Int
    @Published var attendance: Load<[AttendanceRow]> = .idle
    @Published var counts: [String: (attended: Int, total: Int)] = [:]
    @Published var grades: Load<Grades> = .idle
    @Published var exams: Load<[Exam]> = .idle
    @Published var subjects: Load<SubjectsInfo> = .idle
    @Published var fees: Load<[Fee]> = .idle
    @Published var profile: Load<Profile> = .idle
    @Published var photo: Data?
    @Published var sessionReady: Load<Bool> = .idle

    init(auth: AuthState, service: JiitService? = nil) {
        self.auth = auth
        self.service = service ?? JiitService(api: auth.api)
        let saved = UserDefaults.standard.integer(forKey: auth.targetKey())
        target = saved == 0 ? AttendanceMath.defaultTarget : saved
    }

    private var token: String { auth.login?.token ?? "" }

    func setTarget(_ value: Int) {
        target = value
        UserDefaults.standard.set(value, forKey: auth.targetKey())
    }

    /// Runs a portal call, turning an ended session into a sign-out and everything else into a message.
    private func run<T>(_ body: () async throws -> T) async -> Result<T, Error> {
        do { return .success(try await body()) } catch {
            if (error as? APIError) == .sessionExpired { auth.signOut() }
            return .failure(error)
        }
    }

    private func message(_ error: Error) -> String { error.localizedDescription }

    func bootstrap() async {
        guard let login = auth.login else { return }
        if case .loaded = sessionReady { return }
        sessionReady = .loading
        if login.isDemo {
            _ = await run { try await service.sdkLogin(token: login.token, userId: login.userId) }
        }
        switch await run({ try await service.session(token: token) }) {
        case .success(let s):
            semesters = s.semesters
            if selectedSemester == nil || !s.semesters.contains(where: { $0 == selectedSemester }) {
                selectedSemester = s.semesters.first
            }
            sessionReady = .loaded(true)
        case .failure(let e):
            sessionReady = .failed(message(e))
        }
    }

    func loadAttendance(refresh: Bool = false) async {
        guard let sem = selectedSemester else { return }
        if !refresh, case .loaded = attendance { return }
        if attendance.value == nil { attendance = .loading }
        switch await run({ try await service.attendance(token: token, semester: sem.id, refresh: refresh) }) {
        case .success(let rows):
            attendance = .loaded(rows)
            if rows.contains(where: { $0.total == nil }) {
                if let c = await run({ try await service.attendanceCounts(token: token, semester: sem.id) }).success { counts = c }
            }
        case .failure(let e):
            if attendance.value == nil { attendance = .failed(message(e)) }
        }
    }

    func selectSemester(_ sem: Semester) async {
        selectedSemester = sem
        attendance = .idle
        counts = [:]
        subjects = .idle
        await loadAttendance()
    }

    func loadGrades(refresh: Bool = false) async { await fill(\.grades, refresh) { try await self.service.grades(token: self.token, refresh: refresh) } }
    func loadExams(refresh: Bool = false) async { await fill(\.exams, refresh) { try await self.service.exams(token: self.token, refresh: refresh) } }
    func loadFees(refresh: Bool = false) async { await fill(\.fees, refresh) { try await self.service.fees(token: self.token, refresh: refresh) } }

    func loadSubjects(refresh: Bool = false) async {
        guard let sem = selectedSemester else { return }
        await fill(\.subjects, refresh) { try await self.service.subjects(token: self.token, semester: sem.id, refresh: refresh) }
    }

    func loadProfile(refresh: Bool = false) async {
        await fill(\.profile, refresh) { try await self.service.profile(token: self.token, refresh: refresh) }
        if photo == nil, let source = profile.value?.photoSource {
            photo = await run({ try await service.profilePhoto(token: token, source: source) }).success
        }
    }

    private func fill<T>(_ path: ReferenceWritableKeyPath<PortalStore, Load<T>>, _ refresh: Bool, _ fetch: () async throws -> T) async {
        if !refresh, case .loaded = self[keyPath: path] { return }
        if self[keyPath: path].value == nil { self[keyPath: path] = .loading }
        switch await run(fetch) {
        case .success(let v): self[keyPath: path] = .loaded(v)
        case .failure(let e): if self[keyPath: path].value == nil { self[keyPath: path] = .failed(message(e)) }
        }
    }

    func resetAll() {
        semesters = []; selectedSemester = nil
        attendance = .idle; counts = [:]; grades = .idle; exams = .idle
        subjects = .idle; fees = .idle; profile = .idle; photo = nil; sessionReady = .idle
    }
}

extension Result {
    var success: Success? { if case .success(let v) = self { return v }; return nil }
}
