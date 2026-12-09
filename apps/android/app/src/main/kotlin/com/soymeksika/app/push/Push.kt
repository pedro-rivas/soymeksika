package com.soymeksika.app.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.soymeksika.app.MainActivity
import com.soymeksika.app.R

/**
 * Push notifications with Firebase Cloud Messaging.
 *
 * Event announcements ("empezó el evento", "salió el ranking") go to the [EVENTS_TOPIC] topic,
 * so they need no list of device tokens. Personal messages ("te sacaron del top 10") will need
 * the token saved on the server (see [SoyMessagingService.onNewToken]).
 */
object Push {
    private const val TAG = "SoyPush"
    const val EVENTS_TOPIC = "eventos"
    const val EVENTS_CHANNEL = "eventos"

    /** Called when the player turns event notifications on or off. */
    fun setEventsSubscribed(enabled: Boolean) {
        val messaging = FirebaseMessaging.getInstance()
        val task = if (enabled) messaging.subscribeToTopic(EVENTS_TOPIC) else messaging.unsubscribeFromTopic(EVENTS_TOPIC)
        task.addOnCompleteListener { Log.d(TAG, "topic $EVENTS_TOPIC subscribed=$enabled ok=${it.isSuccessful}") }
    }

    /** Android 8+ (all supported versions) needs the channel before a notification shows. Safe to repeat. */
    fun createChannels(context: Context) {
        val channel = NotificationChannel(
            EVENTS_CHANNEL,
            context.getString(R.string.push_channel_events),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.push_channel_events_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

/**
 * Shows messages that arrive while the app is in the foreground (in the background, FCM shows
 * notification messages itself using the default channel and icon from the manifest).
 */
// Lint's FCM check predates firebase-messaging 26, which deprecates onNewToken for onRegistered.
@SuppressLint("MissingFirebaseInstanceTokenRefresh")
class SoyMessagingService : FirebaseMessagingService() {

    /** The device's FCM registration changed (onNewToken is deprecated in favor of this). */
    override fun onRegistered(registrationId: String) {
        // TODO(backend): save the registration under the signed-in user in Firestore for personal pushes.
        Log.d(TAG, "FCM registration updated")
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"].orEmpty()
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!canNotify) return

        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, Push.EVENTS_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_soymeksika)
            .setColor(ContextCompat.getColor(this, R.color.rosa))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(this).notify(message.messageId.hashCode(), notification)
    }

    private companion object {
        const val TAG = "SoyPush"
    }
}
