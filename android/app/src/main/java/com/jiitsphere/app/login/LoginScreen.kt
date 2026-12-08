package com.jiitsphere.app.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewCompat
import com.jiitsphere.app.App
import com.jiitsphere.app.R
import com.jiitsphere.app.core.ApiError
import com.jiitsphere.app.core.LinkCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(app: App, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showGoogle by remember { mutableStateOf(false) }
    var showCode by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    val service = app.service
    val auth = app.auth

    fun attempt(work: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            try { work() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Sign in failed." } finally { busy = false }
        }
    }

    fun demo() = attempt {
        val r = service.demoLogin()
        service.sdkLogin(r.token, r.user.userId)
        auth.signIn(r.token, r.user.userId, true)
    }

    fun redeem() {
        val normalized = LinkCode.extract(code)
        if (!LinkCode.isComplete(normalized)) { error = "Enter the 8 character code from jiitsphere.com."; return }
        attempt {
            val r = service.redeem(normalized)
            service.sdkLogin(r.token, r.user.userId)
            showCode = false
            code = ""
            auth.signIn(r.token, r.user.userId, r.user.isDemo)
        }
    }

    fun google(login: Map<String, Any?>) {
        showGoogle = false
        attempt {
            val r = service.portalGoogle(login)
            val real = service.sdkLogin(r.token, r.user.userId, r.relaySessionId)
            if (!real) throw ApiError.Server("The portal did not return your real data. Please try signing in again.")
            auth.signIn(r.token, r.user.userId, false)
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Image(painterResource(R.drawable.logo), null, Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)))
            Text("JiitSphere", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(
                "Attendance, grades, exams and fees from your JIIT portal, in one place.",
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1f))
            error?.takeIf { !showCode }?.let {
                Text(it, Modifier.padding(bottom = 12.dp).testTag("login-error"), MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            Button({ showGoogle = true }, Modifier.fillMaxWidth().testTag("google-signin"), !busy) {
                Icon(Icons.Outlined.AccountCircle, null); Text("  Sign in with Google")
            }
            OutlinedButton({ code = ""; error = null; showCode = true }, Modifier.fillMaxWidth().padding(top = 10.dp).testTag("link-code"), !busy) {
                Icon(Icons.Outlined.Pin, null); Text("  Use a link code")
            }
            TextButton(::demo, Modifier.padding(top = 4.dp, bottom = 24.dp).testTag("try-demo"), !busy) { Text("Try demo") }
        }
        if (busy) Surface(Modifier.align(Alignment.Center), RoundedCornerShape(14.dp), MaterialTheme.colorScheme.surfaceVariant, shadowElevation = 6.dp) {
            CircularProgressIndicator(Modifier.padding(24.dp))
        }
    }

    if (showCode) ModalBottomSheet({ showCode = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).imePadding().navigationBarsPadding(), Arrangement.spacedBy(12.dp)) {
            Text("Link code", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                code, { code = LinkCode.extract(it) }, Modifier.fillMaxWidth().testTag("code-field"),
                placeholder = { Text("ABCD2345") }, singleLine = true,
                textStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            Text(
                "Open jiitsphere.com on your computer, sign in with the extension and copy the 8 character link code. It works once and expires after 2 minutes.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(::redeem, Modifier.fillMaxWidth().testTag("redeem"), LinkCode.isComplete(code) && !busy) { Text("Link account") }
        }
    }

    if (showGoogle) GoogleSheet(onClose = { showGoogle = false }, onLogin = ::google)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoogleSheet(onClose: () -> Unit, onLogin: (Map<String, Any?>) -> Unit) {
    androidx.compose.ui.window.Dialog(onClose, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("JIIT Portal") },
                    navigationIcon = { IconButton(onClose) { Icon(Icons.Outlined.Close, "Cancel") } },
                )
                PortalWebView(onLogin, Modifier.fillMaxSize())
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun PortalWebView(onLogin: (Map<String, Any?>) -> Unit, modifier: Modifier) {
    val current by rememberUpdatedLogin(onLogin)
    AndroidView(modifier = modifier, factory = { ctx ->
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = LoginCapture.USER_AGENT
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            android.webkit.CookieManager.getInstance().let { it.removeAllCookies(null); it.setAcceptThirdPartyCookies(this, true) }

            var delivered = false
            addJavascriptInterface(object {
                @JavascriptInterface
                fun postLogin(message: String) {
                    val login = LoginCapture.parse(message) ?: return
                    post {
                        if (!delivered) { delivered = true; current(login) }
                    }
                }
            }, LoginCapture.BRIDGE)

            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(this, LoginCapture.userScript, setOf("https://*"))
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    return !(uri.scheme == "https" && LoginCapture.isAllowed(uri.host))
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                        view.evaluateJavascript(LoginCapture.userScript, null)
                    }
                }
            }
            loadUrl(LoginCapture.PORTAL_URL)
        }
    }, onRelease = { it.removeJavascriptInterface(LoginCapture.BRIDGE); it.destroy() })
}

@Composable
private fun rememberUpdatedLogin(f: (Map<String, Any?>) -> Unit) = androidx.compose.runtime.rememberUpdatedState(f)
