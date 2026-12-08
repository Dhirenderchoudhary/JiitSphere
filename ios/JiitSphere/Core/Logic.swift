import Foundation

enum AttendanceMath {
    static let targets = [60, 65, 70, 75, 80, 85, 90, 100]
    static let defaultTarget = 75

    enum Guidance: Equatable {
        case canMiss(Int)
        case needAttend(Int)

        var label: String {
            switch self {
            case .canMiss(let n): return "Can miss \(n)"
            case .needAttend(let n): return "Need to attend \(n)"
            }
        }

        var isSafe: Bool { if case .canMiss = self { return true }; return false }
    }

    /// Same formulas as the web's missOrNeedText.
    static func guidance(attended: Int, total: Int, target: Int) -> Guidance? {
        guard total > 0, target > 0 else { return nil }
        if target >= 100 {
            return attended >= total ? .canMiss(0) : .needAttend(max(total - attended, 0))
        }
        let current = Double(attended) * 100 / Double(total)
        if current >= Double(target) {
            let miss = Int((Double(attended) * 100 / Double(target) - Double(total)).rounded(.down))
            return .canMiss(max(miss, 0))
        }
        let needed = Int(((Double(target * total) - Double(100 * attended)) / Double(100 - target)).rounded(.up))
        return .needAttend(max(needed, 0))
    }

    static func guidance(for row: AttendanceRow, target: Int) -> Guidance? {
        if let attended = row.attended, let total = row.total, total > 0 {
            return guidance(attended: attended, total: total, target: target)
        }
        if row.canMiss > 0 { return .canMiss(row.canMiss) }
        if row.needAttend > 0 { return .needAttend(row.needAttend) }
        return nil
    }

    static func isSafe(percent: Double, target: Int) -> Bool { percent >= Double(target) }

    static func monthSummary(_ days: [AttendanceDay]) -> [(key: String, present: Int, total: Int)] {
        var map: [String: (Int, Int)] = [:]
        for day in days {
            let key = String(day.date.prefix(7))
            var entry = map[key] ?? (0, 0)
            entry.1 += 1
            if day.present { entry.0 += 1 }
            map[key] = entry
        }
        return map.keys.sorted(by: >).map { (key: $0, present: map[$0]!.0, total: map[$0]!.1) }
    }
}

enum FeeStatus: String {
    case paid = "Paid"
    case partial = "Partially Paid"
    case unpaid = "Unpaid"
    case unknown = "Unknown"

    static func derive(totalDemand: Double, paid: Double, due: Double, rawStatus: String) -> FeeStatus {
        if due <= 0 && paid > 0 { return .paid }
        if paid > 0 && due > 0 { return .partial }
        if totalDemand > 0 && paid <= 0 { return .unpaid }
        let raw = rawStatus.lowercased()
        if raw.contains("partial") { return .partial }
        if ["paid", "clear", "settled"].contains(where: raw.contains) { return .paid }
        if ["pending", "unpaid", "due"].contains(where: raw.contains) { return .unpaid }
        return .unknown
    }
}

enum Money {
    static func inr(_ value: Double) -> String {
        let f = NumberFormatter()
        f.numberStyle = .currency
        f.currencyCode = "INR"
        f.locale = Locale(identifier: "en_IN")
        f.maximumFractionDigits = 2
        f.minimumFractionDigits = 0
        return f.string(from: NSNumber(value: value)) ?? "₹\(Int(value))"
    }
}

enum ExamDate {
    private static let calendar = Calendar(identifier: .gregorian)

    static func parse(_ raw: String) -> Date? {
        let text = raw.trimmingCharacters(in: .whitespaces)
        guard !text.isEmpty else { return nil }
        if text.range(of: #"^\d{13}$"#, options: .regularExpression) != nil, let ms = Double(text) {
            return Date(timeIntervalSince1970: ms / 1000)
        }
        if text.range(of: #"^\d{10}$"#, options: .regularExpression) != nil, let s = Double(text) {
            return Date(timeIntervalSince1970: s)
        }
        if let m = match(#"^(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})"#, in: text), m.count == 3 {
            let year = m[2] < 100 ? (m[2] >= 70 ? 1900 + m[2] : 2000 + m[2]) : m[2]
            return make(year: year, month: m[1], day: m[0])
        }
        if let m = match(#"^(\d{4})[/-](\d{1,2})[/-](\d{1,2})"#, in: text), m.count == 3 {
            return make(year: m[0], month: m[1], day: m[2])
        }
        return nil
    }

    private static func match(_ pattern: String, in text: String) -> [Int]? {
        guard let regex = try? NSRegularExpression(pattern: pattern),
              let m = regex.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)) else { return nil }
        return (1..<m.numberOfRanges).compactMap { Range(m.range(at: $0), in: text).flatMap { Int(text[$0]) } }
    }

    private static func make(year: Int, month: Int, day: Int) -> Date? {
        calendar.date(from: DateComponents(year: year, month: month, day: day))
    }

    static func label(_ date: Date) -> String {
        let f = DateFormatter()
        f.dateFormat = "EEE, d MMM yyyy"
        return f.string(from: date)
    }
}

enum LinkCode {
    static let alphabet = Set("ABCDEFGHJKLMNPQRSTUVWXYZ23456789")
    static let length = 8

    /// Uppercases and drops separators and look-alike letters the backend never issues.
    static func normalize(_ raw: String) -> String {
        String(raw.uppercased().filter { alphabet.contains($0) }.prefix(length))
    }

    static func isComplete(_ raw: String) -> Bool { normalize(raw).count == length }

    /// Accepts a bare code or a jiitsphere.com/link?code=... address from a scanned QR code.
    static func extract(from raw: String) -> String {
        if let url = URL(string: raw.trimmingCharacters(in: .whitespacesAndNewlines)),
           let code = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "code" })?.value {
            return normalize(code)
        }
        return normalize(raw)
    }
}
