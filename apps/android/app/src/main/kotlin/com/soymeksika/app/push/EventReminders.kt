package com.soymeksika.app.push

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.soymeksika.app.R
import com.soymeksika.app.data.model.GameEvent
import com.soymeksika.app.data.model.UpcomingEvent
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * "Avísame cuando empiece": a notification on this phone when a joined event starts.
 *
 * Two triggers, no server needed: an alarm (exact when the phone allows it, else within 10
 * minutes), so it arrives on time, and a WorkManager job as the backup, since alarms are lost when
 * the phone restarts and WorkManager jobs are not. Whichever runs first shows the notification; the
 * other finds it already shown and does nothing.
 *
 * Joining is also saved in Firestore (events/{id}/joined/{uid}), and Home calls [sync] with every
 * upcoming event it shows: that reschedules after a reinstall or when an event's start time moves,
 * and cancels the reminder when the player leaves the event.
 */
class EventReminders(context: Context) {
    private val app = context.applicationContext
    private val work = WorkManager.getInstance(app)
    private val alarms = app.getSystemService(AlarmManager::class.java)

    /** eventId -> startsAt (epoch ms) of the reminder already scheduled, so [sync] only touches what changed. */
    private val scheduled = prefs(app)

    fun sync(upcoming: List<UpcomingEvent>) {
        for (u in upcoming) if (u.joined) schedule(u.event) else cancel(u.event.id)
    }

    fun schedule(event: GameEvent) {
        val at = event.startsAt.toEpochMilli()
        if (scheduled.getLong(event.id, -1) == at) return
        scheduled.edit { putLong(event.id, at) }

        val delay = Duration.between(Instant.now(), event.startsAt).coerceAtLeast(Duration.ZERO)
        val request = OneTimeWorkRequestBuilder<EventStartWorker>()
            .setInitialDelay(delay)
            .setInputData(workDataOf(KEY_ID to event.id, KEY_NAME to event.name, KEY_STARTS to at, KEY_ENDS to event.endsAt.toEpochMilli()))
            .addTag(TAG)
            .build()
        work.enqueueUniqueWork(workName(event.id), ExistingWorkPolicy.REPLACE, request)

        val alarm = alarmIntent(event.id, event.name, at, event.endsAt.toEpochMilli())
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, ALARM_WINDOW_MS, alarm)
        }
    }

    fun cancel(eventId: String) {
        if (!scheduled.contains(eventId)) return
        work.cancelUniqueWork(workName(eventId))
        cancelAlarm(eventId)
        scheduled.edit { remove(eventId) }
    }

    /** On sign-out: the reminders belong to the account that joined. */
    fun cancelAll() {
        work.cancelAllWorkByTag(TAG)
        scheduled.all.keys.forEach(::cancelAlarm)
        scheduled.edit { clear() }
    }

    private fun alarmIntent(eventId: String, name: String, startsAt: Long, endsAt: Long): PendingIntent =
        PendingIntent.getBroadcast(
            app,
            eventId.hashCode(),
            Intent(app, EventStartReceiver::class.java)
                .setAction(ACTION_START)
                .setData(Uri.fromParts("event", eventId, null))
                .putExtra(KEY_ID, eventId)
                .putExtra(KEY_NAME, name)
                .putExtra(KEY_STARTS, startsAt)
                .putExtra(KEY_ENDS, endsAt),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun cancelAlarm(eventId: String) = cancelAlarm(app, eventId)

    internal companion object {
        const val TAG = "event-start"
        const val ACTION_START = "com.soymeksika.app.EVENT_START"
        const val KEY_ID = "eventId"
        const val KEY_NAME = "name"
        const val KEY_STARTS = "startsAt"
        const val KEY_ENDS = "endsAt"

        /** Without the exact-alarm permission: shown at most 10 minutes after the start. */
        const val ALARM_WINDOW_MS = 10 * 60 * 1000L

        private val ENDS: DateTimeFormatter =
            DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es-MX")).withZone(ZoneId.systemDefault())

        fun workName(eventId: String) = "event-start-$eventId"

        fun prefs(context: Context) = context.getSharedPreferences("event_reminders", Context.MODE_PRIVATE)

        fun cancelAlarm(context: Context, eventId: String) {
            val existing = PendingIntent.getBroadcast(
                context,
                eventId.hashCode(),
                Intent(context, EventStartReceiver::class.java).setAction(ACTION_START).setData(Uri.fromParts("event", eventId, null)),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
            ) ?: return
            context.getSystemService(AlarmManager::class.java).cancel(existing)
            existing.cancel()
        }

        /**
         * Shows "¡Empezó <evento>!" once: only while this reminder (same event, same start time) is
         * still scheduled, so the alarm and the backup job don't both show it, and a reminder for an
         * old start time does nothing after the event moved. [fromAlarm] says which trigger this
         * is, so it cancels the other one (a worker can't cancel its own running job).
         */
        @Synchronized
        fun fire(context: Context, eventId: String, name: String, startsAt: Long, endsAt: Long, fromAlarm: Boolean) {
            val app = context.applicationContext
            val prefs = prefs(app)
            if (prefs.getLong(eventId, -1) != startsAt) return
            prefs.edit(commit = true) { remove(eventId) }
            if (fromAlarm) WorkManager.getInstance(app).cancelUniqueWork(workName(eventId)) else cancelAlarm(app, eventId)

            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!canNotify) return

            Push.createChannels(app)
            // The launcher intent brings the app's existing task forward instead of starting a new one.
            val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                ?: return
            val open = PendingIntent.getActivity(app, eventId.hashCode(), launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val body = app.getString(R.string.reminder_body, ENDS.format(Instant.ofEpochMilli(endsAt)))
            val notification = NotificationCompat.Builder(app, Push.EVENTS_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_soymeksika)
                .setColor(ContextCompat.getColor(app, R.color.rosa))
                .setContentTitle(app.getString(R.string.reminder_title, name))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            @Suppress("MissingPermission") // checked above
            NotificationManagerCompat.from(app).notify(eventId.hashCode(), notification)
        }
    }
}

/** The on-time trigger: the alarm set by [EventReminders.schedule]. */
class EventStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != EventReminders.ACTION_START) return
        val id = intent.getStringExtra(EventReminders.KEY_ID) ?: return
        val name = intent.getStringExtra(EventReminders.KEY_NAME) ?: return
        EventReminders.fire(
            context,
            id,
            name,
            intent.getLongExtra(EventReminders.KEY_STARTS, -1),
            intent.getLongExtra(EventReminders.KEY_ENDS, 0),
            fromAlarm = true,
        )
    }
}

/** The backup trigger, which survives a phone restart (alarms don't). */
class EventStartWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val id = inputData.getString(EventReminders.KEY_ID) ?: return Result.success()
        val name = inputData.getString(EventReminders.KEY_NAME) ?: return Result.success()
        EventReminders.fire(
            applicationContext,
            id,
            name,
            inputData.getLong(EventReminders.KEY_STARTS, -1),
            inputData.getLong(EventReminders.KEY_ENDS, 0),
            fromAlarm = false,
        )
        return Result.success()
    }
}
