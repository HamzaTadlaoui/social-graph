package io.github.hamzatadlaoui.socialgraph

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.lock.AppLock
import io.github.hamzatadlaoui.socialgraph.reminders.BirthdayReminders
import io.github.hamzatadlaoui.socialgraph.ui.SocialGraphApp
import io.github.hamzatadlaoui.socialgraph.ui.lock.LockGate
import io.github.hamzatadlaoui.socialgraph.ui.theme.SocialGraphTheme

class MainActivity : ComponentActivity() {

    // Only does anything before Android 13, where the app has to apply a
    // language picked in Settings itself; see AppLanguage.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppLock.start(this)
        // Again on every start: a force-stop clears the alarm too, and
        // setting it again only replaces the one already there.
        BirthdayReminders.schedule(this)

        val container = AppContainer.get(this)
        // Turned round, or brought back after being put away: the file that
        // came with the first start has been dealt with by now.
        if (savedInstanceState == null) incoming = fileIn(intent)

        setContent {
            SocialGraphTheme {
                // Behind the lock like everything else: nothing of a file is
                // shown, or read, before the phone knows whose hand it is in.
                LockGate {
                    val locked by AppLock.locked.collectAsStateWithLifecycle()
                    SocialGraphApp(container, incoming.takeUnless { locked }, onIncomingTaken = { incoming = null })
                }
            }
        }
    }

    /** A file another app has asked this one to open, until the screen for it has taken it. */
    private var incoming by mutableStateOf<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        fileIn(intent)?.let { incoming = it }
    }

    /**
     * The file in "Open with" or "Share": only ever one that another app hands
     * over itself. A bare path, or one of this app's own files coming back
     * round, would be somebody trying something.
     */
    private fun fileIn(intent: Intent?): Uri? {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        } ?: return null
        return uri.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT && it.authority?.startsWith(packageName) != true }
    }

    override fun onStart() {
        super.onStart()
        AppLock.returned()
    }

    // Turning the phone round stops this activity too, to start another at
    // once; that is not leaving the app.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppLock.left()
    }
}
