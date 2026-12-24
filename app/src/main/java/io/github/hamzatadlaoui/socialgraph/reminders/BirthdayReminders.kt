package io.github.hamzatadlaoui.socialgraph.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.hamzatadlaoui.socialgraph.AppLanguage
import io.github.hamzatadlaoui.socialgraph.MainActivity
import io.github.hamzatadlaoui.socialgraph.R
import io.github.hamzatadlaoui.socialgraph.data.PersonEntity
import io.github.hamzatadlaoui.socialgraph.data.SocialGraphDatabase
import io.github.hamzatadlaoui.socialgraph.model.Occasion
import io.github.hamzatadlaoui.socialgraph.model.Occasions
import io.github.hamzatadlaoui.socialgraph.ui.calendar.OccasionText
import androidx.core.content.edit
import java.util.TimeZone

/**
 * A notification on the morning of each date on the Calendar - a birthday,
 * a wedding anniversary, the day someone died, a yearly event, a person's
 * own date, an event that is today - off unless it is turned on in Settings.
 * Still called birthday reminders inside, as it began, so a phone that had
 * them on keeps them on.
 *
 * No library: one alarm a day, set with a half-hour window so that it needs
 * no exact-alarm permission and the phone can fold it in with whatever else
 * wakes it; each time it goes off it sets the next. [BirthdayReceiver] sets
 * it again after a restart, when the phone forgets every alarm.
 *
 * Nothing leaves the phone. On the lock screen the notification only says
 * how many dates there are today: whose is for whoever unlocks it.
 */
object BirthdayReminders {

    const val ACTION_CHECK = "io.github.hamzatadlaoui.socialgraph.action.CHECK_BIRTHDAYS"

    private const val CHANNEL = "birthdays"
    private const val NOTIFICATION = 1
    private const val WINDOW = 30 * 60_000L

    fun isOn(context: Context): Boolean = prefs(context).getBoolean(KEY_ON, false)

    fun turnOn(context: Context) {
        prefs(context).edit().putBoolean(KEY_ON, true).apply()
        schedule(context)
    }

    fun turnOff(context: Context) {
        prefs(context).edit().putBoolean(KEY_ON, false).apply()
        alarms(context).cancel(check(context))
        NotificationManagerCompat.from(context).cancel(NOTIFICATION)
    }

    /** Sets tomorrow's alarm (or today's, before nine). Setting it again replaces it, so this is safe to call at any time. */
    fun schedule(context: Context) {
        if (!isOn(context)) return
        val at = ReminderSchedule.nextAt(System.currentTimeMillis(), TimeZone.getDefault())
        alarms(context).setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW, check(context))
    }

    /**
     * Posts today's reminder, if anyone has a birthday today and it has not
     * been posted already. Reads the database, so never on the main thread.
     */
    suspend fun check(context: Context, catchingUp: Boolean) {
        if (!isOn(context)) return
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        val prefs = prefs(context)
        if (!ReminderSchedule.due(now, zone, prefs.getLong(KEY_LAST, Long.MIN_VALUE), catchingUp)) return

        val today = ReminderSchedule.dayOf(now, zone)
        val db = SocialGraphDatabase.get(context)
        val people = db.people().snapshot()
        val todays = Occasions.upcoming(
            people = people,
            ties = db.relationships().snapshot(),
            events = db.events().snapshot(),
            dates = db.personDates().snapshot(),
            today = today,
            within = 0,
        )

        // Only a reminder that was really shown is done for the day: with
        // notifications switched off, turning them on at noon still says so.
        if (todays.isEmpty() || post(context, todays, people.associateBy { it.id })) {
            prefs.edit { putLong(KEY_LAST, today.epochDay) }
        }
    }

    /** False when the phone would not show it. */
    private fun post(context: Context, todays: List<Occasion>, people: Map<String, PersonEntity>): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false

        // In the language picked in Settings, which before Android 13 only
        // the app's own screens know about.
        val words = AppLanguage.wrap(context)
        val arabic = words.resources.getBoolean(R.bool.prefer_arabic_names)

        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(words.getString(R.string.reminder_channel))
                .setDescription(words.getString(R.string.reminder_channel_hint))
                .build(),
        )

        val count = todays.size
        val howMany = words.resources.getQuantityString(R.plurals.reminder_count, count, count.toString())
        val nameOf = { id: String -> people[id]?.shownName(arabic) }
        fun title(occasion: Occasion) = OccasionText.title(words.resources, occasion, nameOf)
        fun detail(occasion: Occasion) = OccasionText.detail(words.resources, occasion)

        val (title, text) = if (count == 1) {
            val occasion = todays.single()
            title(occasion) to
                listOf(words.getString(R.string.birthday_today), detail(occasion)).filter { it.isNotEmpty() }.joinToString(" · ")
        } else {
            howMany to todays.joinToString(", ") { title(it) }
        }

        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val onLockScreen = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_birthday)
            .setContentTitle(howMany)
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_birthday)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(onLockScreen)
            .setContentIntent(open)
            .setAutoCancel(true)
        if (count > 1) {
            builder.setStyle(
                NotificationCompat.InboxStyle().also { style ->
                    for (occasion in todays) {
                        style.addLine(listOf(title(occasion), detail(occasion)).filter { it.isNotEmpty() }.joinToString(" · "))
                    }
                },
            )
        }

        return try {
            manager.notify(NOTIFICATION, builder.build())
            true
        } catch (e: SecurityException) {
            // The permission was taken back between the check and now.
            false
        }
    }

    private fun check(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, BirthdayReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun alarms(context: Context): AlarmManager = context.getSystemService(AlarmManager::class.java)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    private const val KEY_ON = "birthdays"
    private const val KEY_LAST = "last_posted_day"
}
