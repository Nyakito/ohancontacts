package com.ohansoftwares.ohancontacts

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import com.ohansoftwares.ohancontacts.core.Birthdays
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread

/** A note on the morning of each birthday, with buttons to call or message. */
object Reminders {
    const val REMIND = "com.ohansoftwares.ohancontacts.BIRTHDAYS"
    private const val CHANNEL = "birthdays"
    private const val AT = 9 // o'clock

    private fun prefs(c: Context) = c.getSharedPreferences("contacts", Context.MODE_PRIVATE)
    fun on(c: Context) = prefs(c).getBoolean("birthdayReminders", false)
    fun turn(c: Context, on: Boolean) { prefs(c).edit().putBoolean("birthdayReminders", on).apply(); sync(c) }

    private fun alarm(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c, ReminderReceiver::class.java).setAction(REMIND),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Sets tomorrow's (or today's, before nine) alarm, or clears it. */
    fun sync(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (!on(c)) { am.cancel(alarm(c)); return }
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atTime(AT, 0)
        if (!at.isAfter(now.plusMinutes(1))) at = at.plusDays(1)
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // A window, not an exact alarm: no special permission, and the phone may batch it.
        am.setWindow(AlarmManager.RTC_WAKEUP, ms, 15 * 60_000L, alarm(c))
    }

    /** Off the main thread: today's birthdays, one note each. */
    fun remind(c: Context, demo: List<com.ohansoftwares.ohancontacts.core.Person>? = null) {
        if (demo == null && c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Birthdays", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "On the morning of someone's birthday"
        })
        val today = LocalDate.now()
        // Only once a day, even if the alarm runs twice.
        if (demo == null && prefs(c).getString("remindedOn", null) == today.toString()) return
        val soon = Birthdays.upcoming(demo ?: PhoneContacts(c).load(), today).filter { it.inDays == 0 }
        soon.forEachIndexed { i, s ->
            val p = s.person
            val first = p.name.substringBefore(' ').ifEmpty { p.name }
            val open = PendingIntent.getActivity(c, 10 + i * 3, Intent(c, MainActivity::class.java).setAction(MainActivity.SHOW)
                .putExtra("id", p.id).putExtra("lookup", p.lookup).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setLargeIcon(Icon.createWithBitmap(Favourites.face(c, p, 128)))
                .setContentTitle("$first's birthday today")
                .setContentText(s.turns?.let { "${p.name} turns $it" } ?: p.name)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setColor(0xFF000000.toInt())
            p.phones.firstOrNull()?.let { ph ->
                val num = Uri.encode(ph.number)
                fun act(label: String, i2: Intent, code: Int) = Notification.Action.Builder(null, label,
                    PendingIntent.getActivity(c, code, i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).build()
                n.addAction(act("Call", Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num")), 11 + i * 3))
                n.addAction(act("Message", Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$num")), 12 + i * 3))
            }
            nm.notify("birthday-" + p.lookup, 1, n.build())
        }
        if (demo == null) prefs(c).edit().putString("remindedOn", today.toString()).apply()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Reminders.REMIND -> {
                val done = goAsync()
                thread {
                    try { runCatching { Reminders.remind(c) } } finally { Reminders.sync(c); done.finish() }
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Reminders.sync(c)
        }
    }
}
