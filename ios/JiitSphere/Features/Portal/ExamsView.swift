import SwiftUI

struct ExamsView: View {
    @ObservedObject var store: PortalStore

    var body: some View {
        LoadView(state: store.exams, retry: { await store.loadExams(refresh: true) }) { exams in
            let sorted = exams.sorted { ($0.timestamp ?? .distantFuture) < ($1.timestamp ?? .distantFuture) }
            let today = Calendar.current.startOfDay(for: Date())
            List {
                if sorted.isEmpty {
                    EmptyState(title: "No exams scheduled", systemImage: "calendar", message: "Your date sheet will show here once published.")
                        .listRowBackground(Color.clear)
                }
                ForEach(sorted) { exam in
                    let past = (exam.timestamp ?? .distantFuture) < today
                    VStack(alignment: .leading, spacing: 6) {
                        HStack {
                            Text(exam.subject).font(.headline).lineLimit(2)
                            Spacer()
                            if past { Pill(text: "Done") }
                        }
                        Text(exam.timestamp.map(ExamDate.label) ?? exam.date).font(.subheadline)
                        if !exam.time.isEmpty { Label(exam.time, systemImage: "clock").font(.subheadline).foregroundStyle(.secondary) }
                        HStack(spacing: 8) {
                            if !exam.slot.isEmpty { Pill(text: "Slot \(exam.slot)").lineLimit(1) }
                            if !exam.room.isEmpty { Pill(text: "Room \(exam.room)").lineLimit(1) }
                            if !exam.seat.isEmpty { Pill(text: "Seat \(exam.seat)").lineLimit(1) }
                        }
                    }
                    .padding(.vertical, 4)
                    .opacity(past ? 0.55 : 1)
                }
            }
            .refreshable { await store.loadExams(refresh: true) }
        }
        .task { await store.loadExams() }
    }
}
