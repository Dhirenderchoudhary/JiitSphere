import SwiftUI

struct AttendanceView: View {
    @ObservedObject var store: PortalStore

    var body: some View {
        LoadView(state: store.attendance, retry: { await store.loadAttendance(refresh: true) }) { rows in
            List {
                Section {
                    HStack {
                        SemesterPicker(store: store)
                        Spacer()
                        Menu {
                            ForEach(AttendanceMath.targets, id: \.self) { t in
                                Button("\(t)%") { store.setTarget(t) }
                            }
                        } label: { Pill(text: "Target \(store.target)%", tint: .accentColor) }
                        .accessibilityIdentifier("target-menu")
                    }
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets())
                }
                if rows.isEmpty {
                    EmptyState(title: "No attendance yet", systemImage: "checkmark.circle", message: "Nothing is recorded for this semester.")
                        .listRowBackground(Color.clear)
                }
                ForEach(rows) { row in
                    NavigationLink {
                        DailyAttendanceView(store: store, row: row)
                    } label: {
                        AttendanceRowView(row: row, counts: store.counts[row.code], target: store.target)
                    }
                }
            }
            .listStyle(.insetGrouped)
            .refreshable { await store.loadAttendance(refresh: true) }
        }
        .task(id: store.selectedSemester) { await store.loadAttendance() }
    }
}

struct AttendanceRowView: View {
    let row: AttendanceRow
    let counts: (attended: Int, total: Int)?
    let target: Int

    var body: some View {
        let resolved = row.total == nil ? (counts.map { row.withCounts(attended: $0.attended, total: $0.total) } ?? row) : row
        let safe = AttendanceMath.isSafe(percent: row.percent, target: target)
        let guidance = AttendanceMath.guidance(for: resolved, target: target)
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(row.name).font(.headline).lineLimit(2)
                    Text(row.code).font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                Text("\(row.percent.trimmed)%").font(.title3.bold()).foregroundStyle(safe ? Color.green : Color.red)
            }
            ProgressView(value: min(row.percent, 100), total: 100).tint(safe ? .green : .red)
            HStack {
                if let a = resolved.attended, let t = resolved.total {
                    Text("\(a) of \(t) classes").font(.caption).foregroundStyle(.secondary)
                }
                Spacer()
                if let guidance { Pill(text: guidance.label, tint: guidance.isSafe ? .green : .red) }
            }
        }
        .padding(.vertical, 4)
    }
}

struct DailyAttendanceView: View {
    @ObservedObject var store: PortalStore
    let row: AttendanceRow
    @State private var state: Load<[AttendanceDay]> = .idle

    var body: some View {
        LoadView(state: state, retry: { await load(refresh: true) }) { days in
            List {
                if days.isEmpty {
                    EmptyState(title: "No classes recorded", systemImage: "calendar")
                } else {
                    Section("By month") {
                        ForEach(AttendanceMath.monthSummary(days), id: \.key) { m in
                            LabeledRow(label: m.key, value: "\(m.present) of \(m.total) present")
                        }
                    }
                    Section("Classes") {
                        ForEach(days) { d in
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(d.date).font(.subheadline.weight(.medium))
                                    if !d.topic.isEmpty { Text(d.topic).font(.caption).foregroundStyle(.secondary) }
                                }
                                Spacer()
                                Pill(text: d.present ? "Present" : "Absent", tint: d.present ? .green : .red)
                            }
                        }
                    }
                }
            }
            .refreshable { await load(refresh: true) }
        }
        .navigationTitle(row.name)
        .navigationBarTitleDisplayMode(.inline)
        .task { await load(refresh: false) }
    }

    private func load(refresh: Bool) async {
        guard let sem = store.selectedSemester, let token = store.auth.login?.token else { return }
        if state.value == nil { state = .loading }
        do {
            let days = try await store.service.dailyAttendance(token: token, semester: sem.id, subject: row.code, refresh: refresh)
            state = .loaded(days.sorted { $0.date > $1.date })
        } catch {
            if (error as? APIError) == .sessionExpired { store.auth.signOut() }
            if state.value == nil { state = .failed(error.localizedDescription) }
        }
    }
}
