import SwiftUI
import QuickLook

struct MaterialsView: View {
    @StateObject private var model = MaterialsViewModel()
    @StateObject private var opener = MaterialOpener()
    @State private var showFilters = false
    @State private var searchText = ""

    var body: some View {
        NavigationStack {
            LoadView(state: model.state, retry: { await model.reload() }) { _ in
                List {
                    if !model.filters.isEmpty { activeFilters }
                    if model.items.isEmpty {
                        EmptyState(title: "No materials found", systemImage: "magnifyingglass", message: "Try removing a filter or changing your search.")
                            .listRowBackground(Color.clear)
                    }
                    ForEach(model.items) { item in
                        Button { Task { await opener.open(item) } } label: { MaterialRow(item: item, loading: opener.loadingID == item.id) }
                            .buttonStyle(.plain)
                            .task { await model.loadMoreIfNeeded(current: item) }
                    }
                    if model.loadingMore { HStack { Spacer(); ProgressView(); Spacer() } }
                }
                .listStyle(.plain)
                .refreshable { await model.reload() }
            }
            .navigationTitle("Study Material")
            .searchable(text: $searchText, prompt: "Search notes, papers, subjects")
            .onSubmit(of: .search) { model.filters.search = searchText }
            .onChange(of: searchText) { _, new in if new.isEmpty { model.filters.search = "" } }
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button { showFilters = true } label: {
                        Image(systemName: model.filters.isEmpty ? "line.3.horizontal.decrease.circle" : "line.3.horizontal.decrease.circle.fill")
                    }
                    .accessibilityLabel("Filters")
                    .accessibilityIdentifier("filters")
                }
            }
            .sheet(isPresented: $showFilters) { FilterSheet(model: model) }
            .quickLookPreview($opener.url)
            .alert("Could not open file", isPresented: Binding(get: { opener.error != nil }, set: { if !$0 { opener.error = nil } })) {
                Button("OK", role: .cancel) {}
            } message: { Text(opener.error ?? "") }
        }
        .task(id: model.filters) { await model.reload() }
    }

    private var activeFilters: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack {
                ForEach(chips, id: \.self) { Pill(text: $0, tint: .accentColor) }
                Button("Clear") { model.clear(); searchText = "" }.font(.caption.weight(.semibold))
            }
        }
        .listRowSeparator(.hidden)
    }

    private var chips: [String] {
        let f = model.filters
        return [f.branch, f.year.map { "Year \($0)" }, f.semester.map { "Sem \($0)" }, f.subject, f.resourceType,
                f.search.isEmpty ? nil : "\"\(f.search)\""].compactMap { $0 }
    }
}

struct MaterialRow: View {
    let item: Material
    let loading: Bool

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon).font(.title2).foregroundStyle(Color.accentColor).frame(width: 34)
            VStack(alignment: .leading, spacing: 3) {
                Text(item.title).font(.subheadline.weight(.semibold)).lineLimit(2)
                Text([item.subject, item.branch, item.semester.map { "Sem \($0)" }].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: "  "))
                    .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                HStack(spacing: 6) {
                    if !item.resourceType.isEmpty { Pill(text: item.resourceType) }
                    if let size = item.sizeLabel { Text(size).font(.caption2).foregroundStyle(.secondary) }
                }
            }
            Spacer()
            if loading { ProgressView() }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }

    private var icon: String {
        switch item.fileType.lowercased() {
        case "pdf": return "doc.richtext"
        case "ppt", "pptx": return "rectangle.on.rectangle"
        case "doc", "docx": return "doc.text"
        default: return "doc"
        }
    }
}

private struct FilterSheet: View {
    @ObservedObject var model: MaterialsViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                menu("Branch", selection: model.filters.branch, values: model.options.branches, label: { $0 }) { model.setBranch($0) }
                menu("Year", selection: model.filters.year, values: model.options.years, label: { "Year \($0)" }) { model.setYear($0) }
                menu("Semester", selection: model.filters.semester, values: model.options.semesters, label: { "Semester \($0)" }) { model.setSemester($0) }
                menu("Subject", selection: model.filters.subject, values: model.options.subjects, label: { $0 }) { model.filters.subject = $0 }
                menu("Type", selection: model.filters.resourceType, values: model.options.resourceTypes,
                     label: { t in "\(t) (\(model.options.resourceTypeCounts[t] ?? 0))" }) { model.filters.resourceType = $0 }
                Section { Button("Clear all", role: .destructive) { model.clear() }.disabled(model.filters.isEmpty) }
            }
            .navigationTitle("Filters")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
        .presentationDetents([.medium, .large])
    }

    private func menu<V: Hashable>(_ title: String, selection: V?, values: [V], label: @escaping (V) -> String, set: @escaping (V?) -> Void) -> some View {
        Picker(title, selection: Binding(get: { selection }, set: { set($0) })) {
            Text("Any").tag(V?.none)
            ForEach(values, id: \.self) { Text(label($0)).tag(V?.some($0)) }
        }
        .pickerStyle(.menu)
    }
}

@MainActor
final class MaterialOpener: ObservableObject {
    @Published var url: URL?
    @Published var loadingID: String?
    @Published var error: String?

    func open(_ item: Material) async {
        guard let remote = item.fileURL else { error = "This material has no file."; return }
        loadingID = item.id
        defer { loadingID = nil }
        let ext = remote.pathExtension.isEmpty ? item.fileType.lowercased() : remote.pathExtension
        let dest = FileManager.default.temporaryDirectory.appendingPathComponent("\(item.id).\(ext)")
        if FileManager.default.fileExists(atPath: dest.path) { url = dest; return }
        do {
            let (tmp, response) = try await URLSession.shared.download(from: remote)
            guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw APIError.server("The file could not be downloaded.") }
            try? FileManager.default.removeItem(at: dest)
            try FileManager.default.moveItem(at: tmp, to: dest)
            url = dest
        } catch let e as URLError where e.code == .notConnectedToInternet {
            error = APIError.offline.localizedDescription
        } catch { self.error = error.localizedDescription }
    }
}
