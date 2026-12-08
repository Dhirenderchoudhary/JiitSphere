import Foundation

enum Load<T> {
    case idle
    case loading
    case loaded(T)
    case failed(String)

    var value: T? { if case .loaded(let v) = self { return v }; return nil }
    var isLoading: Bool { if case .loading = self { return true }; return false }
    var error: String? { if case .failed(let m) = self { return m }; return nil }
    var isIdle: Bool { if case .idle = self { return true }; return false }
}
