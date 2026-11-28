package io.github.hamzatadlaoui.socialgraph.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The morning alarm going off, and the phone restarting or the app being
 * updated - the two moments Android forgets an alarm. Not exported: only
 * the system and the app's own alarm can reach it.
 */
class BirthdayReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val catchingUp = when (intent.action) {
            BirthdayReminders.ACTION_CHECK -> false
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> true
            else -> return
        }
        val app = context.applicationContext
        // Tomorrow's alarm first, so that nothing going wrong below can be
        // what ends the reminders.
        BirthdayReminders.schedule(app)

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                BirthdayReminders.check(app, catchingUp)
            } catch (e: Exception) {
                Log.w(TAG, "Could not check today's birthdays", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BirthdayReceiver"
    }
}
