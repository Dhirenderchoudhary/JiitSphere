package com.jiitsphere.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.jiitsphere.app.login.LoginScreen
import com.jiitsphere.app.materials.MaterialsScreen
import com.jiitsphere.app.portal.PortalScreen
import com.jiitsphere.app.ui.JiitTheme

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as App
        if (intent.getBooleanExtra("resetSession", false) && savedInstanceState == null) app.auth.signOut()
        setContent { JiitTheme { Surface(Modifier.semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) { Root(app) } } }
    }
}

@Composable
private fun Root(app: App) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { app.auth.validateRestoredSession() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Outlined.MenuBook, null) }, Modifier.testTag("tab-materials"), label = { Text("Study Material") })
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Outlined.School, null) }, Modifier.testTag("tab-portal"), label = { Text("Portal") })
            }
        },
    ) { pad ->
        val login by app.auth.login.collectAsState()
        if (tab == 0) MaterialsScreen(app.service, Modifier.padding(pad))
        else if (login == null) LoginScreen(app, Modifier.padding(pad))
        else PortalScreen(app, login!!.userId, Modifier.padding(pad))
    }
}
