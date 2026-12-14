package com.anyweb.gecko

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.anyweb.gecko.ui.dashboard.DashboardScreen
import com.anyweb.gecko.ui.dashboard.SharedAppDraft
import com.anyweb.gecko.ui.manage.ManageScreen
import com.anyweb.gecko.ui.theme.AnyWebTheme
import com.anyweb.gecko.util.UrlNormalizer

class MainActivity : ComponentActivity() {

    private var sharedDraft by mutableStateOf<SharedAppDraft?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            sharedDraft = extractSharedDraft(intent)
        }
        enableEdgeToEdge()
        setContent {
            AnyWebTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    var manageVisible by rememberSaveable { mutableStateOf(false) }
                    if (sharedDraft != null && manageVisible) {
                        manageVisible = false
                    }
                    Crossfade(targetState = manageVisible, label = "root") { manage ->
                        if (manage) {
                            ManageScreen(onBack = { manageVisible = false })
                        } else {
                            DashboardScreen(
                                sharedDraft = sharedDraft,
                                onConsumeSharedDraft = { sharedDraft = null },
                                onManage = { manageVisible = true },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractSharedDraft(intent)?.let { sharedDraft = it }
    }

    private fun extractSharedDraft(intent: Intent?): SharedAppDraft? {
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (text.isBlank()) return null

        val rawUrl = URL_REGEX.find(text)?.value ?: text
        val normalized = UrlNormalizer.normalize(rawUrl) ?: return null
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
        val fallbackName = UrlNormalizer.host(normalized)
            ?.substringBefore('.')
            ?.replaceFirstChar { it.uppercase() }
            .orEmpty()

        return SharedAppDraft(
            name = subject ?: fallbackName,
            url = normalized,
        )
    }

    private companion object {
        val URL_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    }
}
