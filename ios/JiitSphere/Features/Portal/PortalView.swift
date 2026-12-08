import SwiftUI

enum PortalSection: String, CaseIterable, Identifiable {
    case attendance = "Attendance", grades = "Grades", exams = "Exams"
    case subjects = "Subjects", fees = "Fees", profile = "Profile"
    var id: String { rawValue }
    var icon: String {
        switch self {
        case .attendance: return "checkmark.circle"
        case .grades: return "chart.bar"
        case .exams: return "calendar"
        case .subjects: return "book"
        case .fees: return "indianrupeesign.circle"
        case .profile: return "person"
        }
    }
}

struct PortalView: View {
    @StateObject private var store: PortalStore
    @State private var section: PortalSection = .attendance

    init(auth: AuthState) { _store = StateObject(wrappedValue: PortalStore(auth: auth)) }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                chips
                Divider()
                content
            }
            .navigationTitle(section.rawValue)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if store.auth.login?.isDemo == true {
                    ToolbarItem(placement: .topBarLeading) { Text("Demo").font(.subheadline.weight(.semibold)).foregroundStyle(.orange).fixedSize() }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button { store.auth.signOut() } label: { Image(systemName: "rectangle.portrait.and.arrow.right") }
                        .accessibilityLabel("Sign out")
                        .accessibilityIdentifier("sign-out")
                }
            }
            .background(Color(.systemGroupedBackground))
        }
        .task { await store.bootstrap() }
    }

    private var chips: some View {
        ScrollViewReader { proxy in
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(PortalSection.allCases) { s in
                    Button { section = s; withAnimation { proxy.scrollTo(s.id, anchor: .center) } } label: {
                        Label(s.rawValue, systemImage: s.icon)
                            .font(.subheadline.weight(.medium))
                            .padding(.horizontal, 12).padding(.vertical, 8)
                            .background(section == s ? Color.accentColor : Color(.tertiarySystemFill), in: Capsule())
                            .foregroundStyle(section == s ? Color(.systemBackground) : Color.primary)
                    }
                    .id(s.id)
                    .accessibilityIdentifier("chip-\(s.rawValue)")
                }
            }
            .padding(.horizontal, 16).padding(.vertical, 10)
        }
        }
    }

    @ViewBuilder private var content: some View {
        switch store.sessionReady {
        case .idle, .loading:
            ProgressView().controlSize(.large).frame(maxWidth: .infinity, maxHeight: .infinity)
        case .failed(let message):
            ErrorState(message: message) { store.sessionReady = .idle; await store.bootstrap() }
        case .loaded:
            switch section {
            case .attendance: AttendanceView(store: store)
            case .grades: GradesView(store: store)
            case .exams: ExamsView(store: store)
            case .subjects: SubjectsView(store: store)
            case .fees: FeesView(store: store)
            case .profile: ProfileView(store: store)
            }
        }
    }
}

struct SemesterPicker: View {
    @ObservedObject var store: PortalStore

    var body: some View {
        Menu {
            ForEach(store.semesters) { sem in
                Button(sem.title) { Task { await store.selectSemester(sem) } }
            }
        } label: {
            HStack {
                Text(store.selectedSemester?.title ?? "Semester").fontWeight(.medium)
                Image(systemName: "chevron.up.chevron.down").font(.caption)
            }
            .padding(.horizontal, 12).padding(.vertical, 8)
            .background(Color(.secondarySystemGroupedBackground), in: Capsule())
        }
        .accessibilityIdentifier("semester-picker")
    }
}

extension Semester {
    var title: String { number.map { "Semester \($0)" } ?? (code.isEmpty ? id : code) }
}
