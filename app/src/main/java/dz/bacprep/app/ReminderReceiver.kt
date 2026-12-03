package dz.bacprep.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** إشعار يومي: وقت المراجعة */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (!Prefs.reminderOn()) return
        postNotification(context)
    }

    private fun postNotification(context: Context) {
        // صلاحية الإشعارات مطلوبة من أندرويد 13
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "reminders"
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(channelId, "تذكير المراجعة", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "تذكير يومي بالمراجعة لموضوعات البكالوريا"
            nm.createNotificationChannel(ch)
        }

        val pi = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val b = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        b.setSmallIcon(R.drawable.ic_stat_notification)
        b.setContentTitle("وقت المراجعة 📚")
        b.setContentText("خصّص 25 دقيقة لحل موضوع بكالوريا اليوم")
        b.setContentIntent(pi)
        b.setAutoCancel(true)
        if (Build.VERSION.SDK_INT < 26) {
            @Suppress("DEPRECATION")
            b.setPriority(Notification.PRIORITY_DEFAULT)
        }

        try {
            nm.notify(2001, b.build())
        } catch (_: Exception) { }
    }
}
