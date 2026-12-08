import SwiftUI

struct SubjectsView: View {
    @ObservedObject var store: PortalStore

    var body: some View {
        LoadView(state: store.subjects, retry: { await store.loadSubjects(refresh: true) }) { info in
            List {
                Section { SemesterPicker(store: store).listRowBackground(Color.clear).listRowInsets(EdgeInsets()) }
                if info.details.isEmpty {
                    EmptyState(title: "No subjects", systemImage: "book", message: "No registered subjects for this semester.")
                        .listRowBackground(Color.clear)
                }
                ForEach(info.details) { s in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(s.name).font(.headline).lineLimit(2)
                        Text(s.code).font(.caption).foregroundStyle(.secondary)
                        HStack {
                            if let c = s.credits { Pill(text: "\(c.trimmed) credits", tint: .accentColor) }
                            if !s.component.isEmpty { Pill(text: s.component) }
                        }
                        if !s.faculty.isEmpty { Text(s.faculty).font(.subheadline).foregroundStyle(.secondary) }
                    }
                    .padding(.vertical, 4)
                }
            }
            .refreshable { await store.loadSubjects(refresh: true) }
        }
        .task(id: store.selectedSemester) { await store.loadSubjects() }
    }
}
