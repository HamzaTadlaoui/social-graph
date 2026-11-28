package io.github.hamzatadlaoui.socialgraph

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.hamzatadlaoui.socialgraph.ui.SocialGraphApp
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

        val container = AppContainer(this)

        setContent {
            SocialGraphTheme {
                SocialGraphApp(container)
            }
        }
    }
}
