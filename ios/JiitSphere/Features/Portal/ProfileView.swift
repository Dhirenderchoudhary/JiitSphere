import SwiftUI

struct ProfileView: View {
    @ObservedObject var store: PortalStore

    private static let shown: [(key: String, label: String)] = [
        ("program", "Program"), ("branchdesc", "Branch"), ("semester", "Semester"), ("sectioncode", "Section"),
        ("batch", "Batch"), ("academicyear", "Academic year"), ("apaarid", "APAAR ID"), ("gender", "Gender"),
        ("dateofbirth", "Date of birth"), ("mobile", "Mobile"), ("instituteemail", "Institute email"),
        ("personalemail", "Personal email"), ("fathername", "Father"), ("mothername", "Mother"),
        ("bloodgroup", "Blood group"), ("category", "Category"), ("nationality", "Nationality"),
    ]

    var body: some View {
        LoadView(state: store.profile, retry: { await store.loadProfile(refresh: true) }) { profile in
            List {
                Section {
                    HStack(spacing: 14) {
                        avatar(profile)
                        VStack(alignment: .leading) {
                            Text(profile.name).font(.title3.bold())
                            Text(profile.fields["enrollmentno"] ?? "").font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                }
                Section("Details") {
                    ForEach(Self.shown.filter { !(profile.fields[$0.key] ?? "").isEmpty }, id: \.key) { item in
                        LabeledRow(label: item.label, value: profile.fields[item.key] ?? "")
                    }
                }
                Section {
                    Button("Sign out", role: .destructive) { store.auth.signOut() }
                }
            }
            .refreshable { await store.loadProfile(refresh: true) }
        }
        .task { await store.loadProfile() }
    }

    @ViewBuilder private func avatar(_ p: Profile) -> some View {
        if let data = store.photo, let image = UIImage(data: data) {
            Image(uiImage: image).resizable().scaledToFill().frame(width: 64, height: 64).clipShape(Circle())
        } else {
            let initials = p.name.split(separator: " ").prefix(2).compactMap { $0.first }.map(String.init).joined()
            Text(initials).font(.title2.bold()).frame(width: 64, height: 64)
                .background(Color(.tertiarySystemFill), in: Circle())
        }
    }
}
