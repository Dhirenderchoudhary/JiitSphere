import SwiftUI

@main
struct JiitSphereApp: App {
    @StateObject private var auth = AuthState()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(auth)
                .task { await auth.validateRestoredSession() }
        }
    }
}

struct RootView: View {
    @State private var tab = 0

    var body: some View {
        TabView(selection: $tab) {
            MaterialsView()
                .tabItem { Label("Study Material", systemImage: "books.vertical") }
                .tag(0)
            PortalTab()
                .tabItem { Label("Portal", systemImage: "graduationcap") }
                .tag(1)
        }
    }
}

struct PortalTab: View {
    @EnvironmentObject private var auth: AuthState

    var body: some View {
        if auth.login == nil {
            LoginView()
        } else {
            PortalView(auth: auth)
                .id(auth.login?.userId)
        }
    }
}
