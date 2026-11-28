package io.github.hamzatadlaoui.socialgraph.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

enum class UnlockOutcome {
    /** The fingerprint, face or screen lock was accepted. */
    UNLOCKED,

    /** Turned away, or given up on: nothing changes. */
    CANCELLED,

    /** The phone has no screen lock, so there is nothing to ask for. */
    NO_SCREEN_LOCK,
}

/**
 * Asking for the phone's own fingerprint, face or screen lock, with the
 * platform alone - no library, in an app that keeps its dependencies few.
 *
 * From Android 10 that is BiometricPrompt, which offers the PIN, pattern or
 * password whenever a finger or face is not to hand. Before 10 BiometricPrompt
 * cannot fall back to the screen lock, so the system's own "confirm your
 * screen lock" screen is used instead, which every version from 5 has.
 *
 * Returns the function that asks; [onResult] hears how it went.
 */
@Composable
fun rememberDeviceUnlock(title: String, onResult: (UnlockOutcome) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentTitle by rememberUpdatedState(title)
    val currentOnResult by rememberUpdatedState(onResult)
    val confirmScreen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        currentOnResult(if (result.resultCode == Activity.RESULT_OK) UnlockOutcome.UNLOCKED else UnlockOutcome.CANCELLED)
    }
    return remember(context) {
        {
            val keyguard = context.getSystemService(KeyguardManager::class.java)
            when {
                !keyguard.isDeviceSecure -> currentOnResult(UnlockOutcome.NO_SCREEN_LOCK)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> prompt(context, currentTitle) { currentOnResult(it) }
                else -> {
                    @Suppress("DEPRECATION")
                    val intent = keyguard.createConfirmDeviceCredentialIntent(currentTitle, null)
                    if (intent == null) currentOnResult(UnlockOutcome.NO_SCREEN_LOCK) else confirmScreen.launch(intent)
                }
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun prompt(context: Context, title: String, onResult: (UnlockOutcome) -> Unit) {
    val builder = BiometricPrompt.Builder(context).setTitle(title)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
    } else {
        @Suppress("DEPRECATION")
        builder.setDeviceCredentialAllowed(true)
    }
    builder.build().authenticate(
        CancellationSignal(),
        context.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onResult(UnlockOutcome.UNLOCKED)
            }

            // A finger not recognised is reported by onAuthenticationFailed
            // and the prompt stays up; an error here is the end of it.
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onResult(
                    if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL) {
                        UnlockOutcome.NO_SCREEN_LOCK
                    } else {
                        UnlockOutcome.CANCELLED
                    },
                )
            }
        },
    )
}

/**
 * Keeps the app's screen out of the recent-apps preview while the lock is on,
 * which would otherwise show the last page open to anyone who swipes up.
 * From Android 13 that alone can be asked for; before it, the only way is
 * FLAG_SECURE, which blocks screenshots of the app too.
 */
fun hideFromRecents(activity: Activity, hide: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        activity.setRecentsScreenshotEnabled(!hide)
    } else if (hide) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
