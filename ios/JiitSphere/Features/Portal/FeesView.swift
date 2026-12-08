import SwiftUI

struct FeesView: View {
    @ObservedObject var store: PortalStore

    var body: some View {
        LoadView(state: store.fees, retry: { await store.loadFees(refresh: true) }) { fees in
            List {
                if fees.isEmpty {
                    EmptyState(title: "No fee records", systemImage: "indianrupeesign.circle").listRowBackground(Color.clear)
                }
                ForEach(fees) { fee in
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text(fee.semesterLabel.isEmpty ? fee.code : fee.semesterLabel).font(.headline)
                            Spacer()
                            Pill(text: fee.status.rawValue, tint: tint(fee.status))
                        }
                        LabeledRow(label: "Total demand", value: Money.inr(fee.totalDemand))
                        LabeledRow(label: "Paid", value: Money.inr(fee.paid))
                        LabeledRow(label: "Due", value: Money.inr(fee.due))
                        if fee.fine > 0 { LabeledRow(label: "Fine", value: Money.inr(fee.fine)) }
                        if !fee.paymentDate.isEmpty { LabeledRow(label: "Last payment", value: fee.paymentDate) }
                    }
                    .padding(.vertical, 4)
                }
            }
            .refreshable { await store.loadFees(refresh: true) }
        }
        .task { await store.loadFees() }
    }

    private func tint(_ s: FeeStatus) -> Color {
        switch s {
        case .paid: return .green
        case .partial: return .orange
        case .unpaid: return .red
        case .unknown: return .secondary
        }
    }
}
