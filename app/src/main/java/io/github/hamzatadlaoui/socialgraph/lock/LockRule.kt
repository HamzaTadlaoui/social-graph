package io.github.hamzatadlaoui.socialgraph.lock

/**
 * When the app is locked, as plain arithmetic on a clock so it can be tested
 * off a phone; [AppLock] feeds it the real one.
 *
 * With the lock on, the app opens locked, and locks again when it comes back
 * after being away for at least [delayMillis]. Only a departure that began
 * after the last time the owner proved themselves counts: the phone's own
 * PIN screen takes the app off the screen while it asks, and coming back from
 * it - in whichever order Android reports the return and the result - must
 * not lock the app again the moment it was opened.
 */
class LockRule(enabled: Boolean, var delayMillis: Long) {

    var enabled: Boolean = enabled
        private set

    var locked: Boolean = enabled
        private set

    private var leftAt: Long? = null
    private var confirmedAt: Long = Long.MIN_VALUE

    /** The app went off the screen (not merely turned round). */
    fun left(now: Long) {
        if (leftAt == null) leftAt = now
    }

    /** The app is back on the screen. */
    fun returned(now: Long) {
        val since = leftAt ?: return
        leftAt = null
        if (enabled && since > confirmedAt && now - since >= delayMillis) locked = true
    }

    /** The owner has just proved themselves: the fingerprint, face or PIN was accepted. */
    fun confirmed(now: Long) {
        confirmedAt = now
        locked = false
    }

    /** Turned on from inside the app: whoever did it is here, so it stays open until they next leave. */
    fun turnOn() {
        enabled = true
    }

    fun turnOff() {
        enabled = false
        locked = false
    }
}
