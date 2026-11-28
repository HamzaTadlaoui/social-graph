package io.github.hamzatadlaoui.socialgraph.lock

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The app lock (section 10, the biometric and the PIN lock in one): off
 * unless someone turns it on in Settings, and then the phone's own
 * fingerprint, face or screen lock opens the app; see [rememberDeviceUnlock].
 * Asking for the phone's PIN rather than one of the app's own means there is
 * no second code to forget, and nothing stored here that could be guessed at.
 *
 * It lives for the process rather than the activity, so turning the phone
 * round does not lock it, while a process the system has since killed opens
 * locked. [MainActivity][io.github.hamzatadlaoui.socialgraph.MainActivity]
 * reports each time the app leaves the screen and comes back; [LockRule]
 * decides. Everything here runs on the main thread.
 *
 * This keeps a passer-by out of an unlocked phone. It does not encrypt
 * anything: the database already sits in the app's private storage, which
 * Android encrypts and keeps from other apps. What leaves that storage is a
 * backup, and that is sealed with a password of its own; see SealedBackup.
 */
object AppLock {

    /** How long the app may be away before it locks again, in minutes; 0 is as soon as it leaves. */
    val delayChoices: List<Int> = listOf(0, 1, 5, 15)

    private var rule: LockRule? = null

    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _delayMinutes = MutableStateFlow(DEFAULT_DELAY)
    val delayMinutes: StateFlow<Int> = _delayMinutes.asStateFlow()

    /** Reads the setting, the first time in a process: which is what makes a cold start open locked. */
    fun start(context: Context) {
        if (rule != null) return
        val prefs = prefs(context)
        val minutes = prefs.getInt(KEY_DELAY, DEFAULT_DELAY).takeIf { it in delayChoices } ?: DEFAULT_DELAY
        rule = LockRule(prefs.getBoolean(KEY_ON, false), minutes * MINUTE)
        publish()
    }

    fun left() = update { left(now()) }

    fun returned() = update { returned(now()) }

    fun confirmed() = update { confirmed(now()) }

    fun turnOn(context: Context) {
        prefs(context).edit().putBoolean(KEY_ON, true).apply()
        update { turnOn() }
    }

    fun turnOff(context: Context) {
        prefs(context).edit().putBoolean(KEY_ON, false).apply()
        update { turnOff() }
    }

    fun setDelay(context: Context, minutes: Int) {
        require(minutes in delayChoices)
        prefs(context).edit().putInt(KEY_DELAY, minutes).apply()
        update { delayMillis = minutes * MINUTE }
    }

    private inline fun update(change: LockRule.() -> Unit) {
        rule?.change()
        publish()
    }

    private fun publish() {
        val rule = rule ?: return
        _locked.value = rule.locked
        _enabled.value = rule.enabled
        _delayMinutes.value = (rule.delayMillis / MINUTE).toInt()
    }

    /** Counts deep sleep too, and cannot be wound back by changing the phone's clock. */
    private fun now(): Long = SystemClock.elapsedRealtime()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("lock", Context.MODE_PRIVATE)

    private const val KEY_ON = "on"
    private const val KEY_DELAY = "delay_minutes"
    private const val DEFAULT_DELAY = 1
    private const val MINUTE = 60_000L
}
