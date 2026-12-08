import SwiftUI

struct GradesView: View {
    @ObservedObject var store: PortalStore
    @State private var selected: String?

    var body: some View {
        LoadView(state: store.grades, retry: { await store.loadGrades(refresh: true) }) { grades in
            let sems = grades.semesters
            let current = selected ?? sems.first?.id
            List {
                if let latest = grades.summaries.first(where: { $0.id == sems.first?.id }) {
                    Section {
                        HStack {
                            stat("CGPA", latest.cgpa?.trimmed ?? "-")
                            Divider()
                            stat("Current SGPA", latest.sgpa?.trimmed ?? "-")
                        }
                    }
                }
                if sems.isEmpty {
                    EmptyState(title: "No grades yet", systemImage: "chart.bar").listRowBackground(Color.clear)
                } else {
                    Section {
                        Picker("Semester", selection: Binding(get: { current ?? "" }, set: { selected = $0 })) {
                            ForEach(sems) { Text($0.title).tag($0.id) }
                        }
                        .accessibilityIdentifier("grade-semester")
                        if let sum = grades.summaries.first(where: { $0.id == current }) {
                            LabeledRow(label: "SGPA", value: sum.sgpa?.trimmed ?? "-")
                            LabeledRow(label: "CGPA", value: sum.cgpa?.trimmed ?? "-")
                            LabeledRow(label: "Credits", value: sum.credits?.trimmed ?? "-")
                        }
                    }
                    Section("Subjects") {
                        ForEach(grades.cards[current ?? ""] ?? []) { row in
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(row.name).font(.subheadline.weight(.medium)).lineLimit(2)
                                    Text("\(row.code)  \(row.credit.map { "\($0.trimmed) credits" } ?? "")").font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Text(row.grade).font(.title3.bold())
                            }
                        }
                    }
                    if let sem = sems.first(where: { $0.id == current }) {
                        Section {
                            NavigationLink("Marks and PDF") { MarksView(store: store, semester: sem) }
                                .accessibilityIdentifier("marks-link")
                        }
                    }
                }
            }
            .refreshable { await store.loadGrades(refresh: true) }
        }
        .task { await store.loadGrades() }
    }

    private func stat(_ label: String, _ value: String) -> some View {
        VStack { Text(value).font(.largeTitle.bold()); Text(label).font(.caption).foregroundStyle(.secondary) }
            .frame(maxWidth: .infinity)
    }
}

struct MarksView: View {
    @ObservedObject var store: PortalStore
    let semester: Semester
    @State private var state: Load<MarksData> = .idle
    @State private var pdf: URL?
    @State private var pdfError: String?
    @State private var downloading = false

    var body: some View {
        LoadView(state: state, retry: { await load(refresh: true) }) { data in
            List {
                if data.courses.isEmpty { EmptyState(title: "No marks published", systemImage: "doc.text") }
                ForEach(data.courses) { course in
                    Section {
                        ForEach(course.exams.indices, id: \.self) { i in
                            let e = course.exams[i]
                            LabeledRow(label: e.name, value: "\(e.obtained?.trimmed ?? "-") / \(e.total?.trimmed ?? "-")")
                        }
                        LabeledRow(label: "Total", value: "\(course.obtained?.trimmed ?? "-") / \(course.full?.trimmed ?? "-")")
                            .fontWeight(.semibold)
                    } header: { Text(course.name) }
                }
                Section {
                    if let pdf {
                        ShareLink(item: pdf) { Label("Share marks PDF", systemImage: "square.and.arrow.up") }
                    } else {
                        Button { Task { await download() } } label: {
                            HStack { Label("Download marks PDF", systemImage: "arrow.down.doc"); if downloading { Spacer(); ProgressView() } }
                        }
                        .disabled(downloading)
                    }
                    if let pdfError { Text(pdfError).font(.footnote).foregroundStyle(.red) }
                }
            }
            .refreshable { await load(refresh: true) }
        }
        .navigationTitle(semester.title)
        .navigationBarTitleDisplayMode(.inline)
        .task { await load(refresh: false) }
    }

    private func load(refresh: Bool) async {
        guard let token = store.auth.login?.token else { return }
        if state.value == nil { state = .loading }
        do { state = .loaded(try await store.service.marksData(token: token, semester: semester, refresh: refresh)) } catch {
            if (error as? APIError) == .sessionExpired { store.auth.signOut() }
            if state.value == nil { state = .failed(error.localizedDescription) }
        }
    }

    private func download() async {
        guard let token = store.auth.login?.token else { return }
        downloading = true
        pdfError = nil
        defer { downloading = false }
        do {
            let data = try await store.service.marksPDF(token: token, semester: semester)
            let url = FileManager.default.temporaryDirectory.appendingPathComponent("Marks-\(semester.code).pdf")
            try data.write(to: url)
            pdf = url
        } catch {
            pdfError = store.auth.login?.isDemo == true ? "The marks PDF is not available in demo mode." : error.localizedDescription
        }
    }
}
