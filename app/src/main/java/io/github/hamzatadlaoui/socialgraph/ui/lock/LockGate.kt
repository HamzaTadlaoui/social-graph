package io.github.hamzatadlaoui.socialgraph.ui.lock

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.lock.AppLock
import io.github.hamzatadlaoui.socialgraph.lock.UnlockOutcome
import io.github.hamzatadlaoui.socialgraph.lock.hideFromRecents
import io.github.hamzatadlaoui.socialgraph.lock.rememberDeviceUnlock
import kotlinx.coroutines.flow.first

/**
 * The whole app, behind the lock when there is one; see [AppLock].
 *
 * The lock is drawn over the app rather than in place of it. Whatever was on
 * the screen stays composed underneath, so a photo or a file being picked in
 * another app still arrives when the lock comes down on the way back, and
 * the page is as it was once it opens. Underneath it is hidden from TalkBack
 * as well as from sight, and loses the keyboard.
 */
@Composable
fun LockGate(content: @Composable () -> Unit) {
    val locked by AppLock.locked.collectAsStateWithLifecycle()
    val enabled by AppLock.enabled.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LaunchedEffect(activity, enabled) {
        if (activity != null) hideFromRecents(activity, enabled)
    }

    Box(Modifier.fillMaxSize()) {
        Box(if (locked) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
            content()
        }
        if (locked) LockScreen()
    }
}

@Composable
private fun LockScreen() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val focus = LocalFocusManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val unlock = rememberDeviceUnlock(stringResource(R.string.unlock_title)) { outcome ->
        when (outcome) {
            UnlockOutcome.UNLOCKED -> AppLock.confirmed()
            // The phone's screen lock has been taken off since the app lock
            // was turned on, which itself took the PIN: there is nothing left
            // to ask for, and no way in otherwise.
            UnlockOutcome.NO_SCREEN_LOCK -> AppLock.turnOff(context)
            UnlockOutcome.CANCELLED -> Unit
        }
    }

    // Ask once each time it locks, as soon as the app is properly in front;
    // after that the button asks again, so turning the prompt away is never
    // answered with the same prompt.
    LaunchedEffect(Unit) {
        focus.clearFocus(force = true)
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        unlock()
    }

    // Back from a locked app leaves it, rather than walking the pages behind.
    BackHandler { activity?.moveTaskToBack(true) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(32.dp),
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(R.string.locked_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 16.dp, bottom = 24.dp),
            )
            Button(onClick = unlock) { Text(stringResource(R.string.unlock)) }
        }
    }
}
