import SwiftUI
import WebKit

@MainActor
final class LoginModel: ObservableObject {
    @Published var busy = false
    @Published var error: String?
    @Published var showGoogle = false
    @Published var showCode = false
    @Published var code = ""

    private let auth: AuthState
    private var service: JiitService { JiitService(api: auth.api) }

    init(auth: AuthState) { self.auth = auth }

    private func attempt(_ work: () async throws -> Void) async {
        busy = true
        error = nil
        defer { busy = false }
        do { try await work() } catch is CancellationError {} catch { self.error = error.localizedDescription }
    }

    func demo() async {
        await attempt {
            let r = try await service.demoLogin()
            try await service.sdkLogin(token: r.token, userId: r.user.userId)
            auth.signIn(token: r.token, userId: r.user.userId, isDemo: true)
        }
    }

    func redeem() async {
        let normalized = LinkCode.extract(from: code)
        guard LinkCode.isComplete(normalized) else { error = "Enter the 8 character code from jiitsphere.com."; return }
        await attempt {
            let r = try await service.redeem(code: normalized)
            try await service.sdkLogin(token: r.token, userId: r.user.userId)
            showCode = false
            code = ""
            auth.signIn(token: r.token, userId: r.user.userId, isDemo: r.user.isDemo)
        }
    }

    func googleCaptured(_ login: [String: Any]) async {
        showGoogle = false
        await attempt {
            let r = try await service.portalGoogle(login: login)
            let real = try await service.sdkLogin(token: r.token, userId: r.user.userId, relaySessionId: r.relaySessionId)
            guard real else { throw APIError.server("The portal did not return your real data. Please try signing in again.") }
            auth.signIn(token: r.token, userId: r.user.userId, isDemo: false)
        }
    }
}

struct LoginView: View {
    @EnvironmentObject private var auth: AuthState
    var body: some View { LoginContent(model: LoginModel(auth: auth)) }
}

private struct LoginContent: View {
    @StateObject var model: LoginModel

    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            Image("Logo").resizable().scaledToFit().frame(width: 84, height: 84)
                .clipShape(RoundedRectangle(cornerRadius: 20))
            Text("JiitSphere").font(.largeTitle.bold()).padding(.top, 16)
            Text("Attendance, grades, exams and fees from your JIIT portal, in one place.")
                .font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
                .padding(.horizontal, 32).padding(.top, 6)
            Spacer()

            VStack(spacing: 12) {
                if let error = model.error {
                    Text(error).font(.footnote).foregroundStyle(.red).multilineTextAlignment(.center)
                        .accessibilityIdentifier("login-error")
                }
                Button { model.showGoogle = true } label: {
                    Label("Sign in with Google", systemImage: "person.crop.circle").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent).controlSize(.large)
                .accessibilityIdentifier("google-signin")

                Button { model.showCode = true } label: {
                    Label("Use a link code", systemImage: "number").frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered).controlSize(.large)
                .accessibilityIdentifier("link-code")

                Button("Try demo") { Task { await model.demo() } }
                    .controlSize(.large)
                    .accessibilityIdentifier("try-demo")
            }
            .disabled(model.busy)
            .padding(.horizontal, 24).padding(.bottom, 32)
        }
        .overlay { if model.busy { ProgressView().controlSize(.large).padding(24).background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14)) } }
        .sheet(isPresented: $model.showGoogle) { GoogleLoginSheet(model: model) }
        .sheet(isPresented: $model.showCode) { CodeSheet(model: model) }
    }
}

private struct CodeSheet: View {
    @ObservedObject var model: LoginModel
    @Environment(\.dismiss) private var dismiss
    @FocusState private var focused: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("ABCD2345", text: $model.code)
                        .textInputAutocapitalization(.characters)
                        .autocorrectionDisabled()
                        .font(.system(.title2, design: .monospaced))
                        .focused($focused)
                        .accessibilityIdentifier("code-field")
                        .onChange(of: model.code) { _, new in
                            let cleaned = LinkCode.extract(from: new)
                            if cleaned != new { model.code = cleaned }
                        }
                } footer: {
                    Text("Open jiitsphere.com on your computer, sign in with the extension and copy the 8 character link code. It works once and expires after 2 minutes.")
                }
                if let error = model.error { Section { Text(error).foregroundStyle(.red).font(.footnote) } }
                Section {
                    Button { Task { await model.redeem() } } label: {
                        HStack { Text("Link account"); if model.busy { Spacer(); ProgressView() } }
                    }
                    .disabled(!LinkCode.isComplete(model.code) || model.busy)
                    .accessibilityIdentifier("redeem")
                }
            }
            .navigationTitle("Link code")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
            .onAppear { model.error = nil; focused = true }
        }
        .presentationDetents([.medium])
    }
}

private struct GoogleLoginSheet: View {
    @ObservedObject var model: LoginModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            PortalWebView { login in Task { await model.googleCaptured(login) } }
                .ignoresSafeArea(edges: .bottom)
                .navigationTitle("JIIT Portal")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
    }
}

struct PortalWebView: UIViewRepresentable {
    let onLogin: ([String: Any]) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onLogin: onLogin) }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .nonPersistent()
        let script = WKUserScript(source: LoginCapture.userScript, injectionTime: .atDocumentStart, forMainFrameOnly: false)
        config.userContentController.addUserScript(script)
        config.userContentController.add(context.coordinator, name: LoginCapture.handlerName)
        let web = WKWebView(frame: .zero, configuration: config)
        web.navigationDelegate = context.coordinator
        web.customUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
        web.load(URLRequest(url: LoginCapture.portalURL))
        return web
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.configuration.userContentController.removeScriptMessageHandler(forName: LoginCapture.handlerName)
    }

    final class Coordinator: NSObject, WKScriptMessageHandler, WKNavigationDelegate {
        let onLogin: ([String: Any]) -> Void
        private var delivered = false

        init(onLogin: @escaping ([String: Any]) -> Void) { self.onLogin = onLogin }

        func userContentController(_ c: WKUserContentController, didReceive message: WKScriptMessage) {
            guard !delivered, let login = LoginCapture.parse(message: message.body) else { return }
            delivered = true
            onLogin(login)
        }

        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
            guard let url = action.request.url else { return .cancel }
            if url.scheme == "about" { return .allow }
            return url.scheme == "https" && LoginCapture.isAllowed(host: url.host) ? .allow : .cancel
        }
    }
}
