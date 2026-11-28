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
import io.github.hamzatadlaoui.socialgraph.model.UpcomingBirthday
import io.github.hamzatadlaoui.socialgraph.model.upcomingBirthdays
import java.util.TimeZone

/**
 * A notification on the morning of someone's birthday - off unless it is
 * turned on in Settings.
 *
 * No library: one alarm a day, set with a half-hour window so that it needs
 * no exact-alarm permission and the phone can fold it in with whatever else
 * wakes it; each time it goes off it sets the next. [BirthdayReceiver] sets
 * it again after a restart, when the phone forgets every alarm.
 *
 * Nothing leaves the phone. On the lock screen the notification only says
 * how many birthdays there are today: whose is for whoever unlocks it.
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
        val people = SocialGraphDatabase.get(context).people().snapshot()
        val byId = people.associateBy { it.id }
        val todays = upcomingBirthdays(people.map { it.id to (it.birth to it.death) }, today, within = 0)
            .mapNotNull { birthday -> byId[birthday.personId]?.let { it to birthday } }

        prefs.edit().putLong(KEY_LAST, today.epochDay).apply()
        if (todays.isNotEmpty()) post(context, todays)
    }

    private fun post(context: Context, todays: List<Pair<PersonEntity, UpcomingBirthday>>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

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
        val howMany = words.resources.getQuantityString(R.plurals.reminder_count, count, count)
        fun turns(birthday: UpcomingBirthday) =
            birthday.turning?.let { words.getString(R.string.birthday_turns, it.toString()) }

        val (title, text) = if (count == 1) {
            val (person, birthday) = todays.single()
            words.getString(R.string.reminder_one, person.shownName(arabic)) to
                listOfNotNull(words.getString(R.string.birthday_today), turns(birthday)).joinToString(" · ")
        } else {
            howMany to todays.joinToString(", ") { it.first.shownName(arabic) }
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
                    for ((person, birthday) in todays) {
                        style.addLine(listOfNotNull(person.shownName(arabic), turns(birthday)).joinToString(" · "))
                    }
                },
            )
        }

        try {
            manager.notify(NOTIFICATION, builder.build())
        } catch (e: SecurityException) {
            // The permission was taken back between the check and now.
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
