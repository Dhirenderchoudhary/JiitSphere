import Foundation

@MainActor
final class MaterialsViewModel: ObservableObject {
    @Published var filters = MaterialFilters()
    @Published var options = BrowseOptions()
    @Published var items: [Material] = []
    @Published var state: Load<Void> = .idle
    @Published var loadingMore = false
    @Published var total = 0

    private let service: JiitService
    private var page = 1
    private var totalPages = 1
    private var generation = 0

    init(service: JiitService = JiitService()) { self.service = service }

    var canLoadMore: Bool { page < totalPages }

    func reload() async {
        generation += 1
        let mine = generation
        page = 1
        if items.isEmpty { state = .loading }
        async let opts = service.browse(branch: filters.branch, year: filters.year, semester: filters.semester, subject: filters.subject)
        do {
            let result = try await service.materials(filters: filters, page: 1)
            guard mine == generation else { return }
            items = result.items
            totalPages = result.totalPages
            total = result.total
            state = .loaded(())
            if let o = try? await opts, mine == generation { options = o }
        } catch is CancellationError {
        } catch {
            guard mine == generation else { return }
            if items.isEmpty { state = .failed(error.localizedDescription) }
        }
    }

    func loadMoreIfNeeded(current: Material) async {
        guard canLoadMore, !loadingMore, current.id == items.last?.id else { return }
        loadingMore = true
        defer { loadingMore = false }
        let mine = generation
        do {
            let result = try await service.materials(filters: filters, page: page + 1)
            guard mine == generation else { return }
            page += 1
            let known = Set(items.map(\.id))
            items += result.items.filter { !known.contains($0.id) }
            totalPages = result.totalPages
        } catch {}
    }

    /// Changing a parent filter drops children that may no longer exist.
    func setBranch(_ v: String?) { filters.branch = v; filters.subject = nil }
    func setYear(_ v: Int?) { filters.year = v; filters.subject = nil }
    func setSemester(_ v: Int?) { filters.semester = v; filters.subject = nil }

    func clear() { filters = MaterialFilters() }
}
