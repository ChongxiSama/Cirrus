package us.chongxi.cirrus

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import us.chongxi.cirrus.ui.CirrusApp
import us.chongxi.cirrus.ui.CirrusViewModel
import us.chongxi.cirrus.ui.Screen
import us.chongxi.cirrus.ui.theme.AppSettings
import us.chongxi.cirrus.ui.theme.CirrusTheme

class MainActivity : ComponentActivity() {
    private lateinit var model: CirrusViewModel

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettings.localizedContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Keep filenames and the account e-mail out of the Recent apps thumbnail. Password entry
        // additionally gets FLAG_SECURE below.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        val container = CirrusApplication.container(applicationContext)
        model = ViewModelProvider(this, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(CirrusViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return CirrusViewModel(container, applicationContext) as T
            }
        })[CirrusViewModel::class.java]
        // A recreated activity replays its original intent; only the first delivery is new work.
        if (savedInstanceState == null) model.enqueueShared(sharedUris(intent))
        // The password/OTP screens must not appear in screenshots. Drive screens stay shareable.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { state ->
                    val secure = state.screen != Screen.FILES
                    window.setFlags(
                        if (secure) WindowManager.LayoutParams.FLAG_SECURE else 0,
                        WindowManager.LayoutParams.FLAG_SECURE,
                    )
                }
            }
        }
        setContent {
            var themeMode by remember { mutableStateOf(AppSettings.themeMode(applicationContext)) }
            var language by remember { mutableStateOf(AppSettings.language(applicationContext)) }
            CirrusTheme(mode = themeMode) {
                CirrusApp(
                    model = model,
                    themeMode = themeMode,
                    onThemeModeChange = { mode ->
                        themeMode = mode
                        AppSettings.setThemeMode(applicationContext, mode)
                    },
                    language = language,
                    onLanguageChange = { choice ->
                        language = choice
                        AppSettings.setLanguage(applicationContext, choice)
                        // Resources are resolved from the base context, so the activity must restart.
                        recreate()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        model.enqueueShared(sharedUris(intent))
    }

    /** Files another app sent here; they are uploaded once a session is available. */
    private fun sharedUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        val streamed = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        if (streamed.isNotEmpty()) return streamed
        // Some senders only populate ClipData.
        val clip = intent.clipData ?: return emptyList()
        return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }
}
