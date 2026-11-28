package io.github.hamzatadlaoui.socialgraph

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

        val container = AppContainer(this)

        setContent {
            SocialGraphTheme {
                LockGate {
                    SocialGraphApp(container)
                }
            }
        }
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
