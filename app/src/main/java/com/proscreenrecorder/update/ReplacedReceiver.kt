package com.proscreenrecorder.update

import com.proscreenrecorder.ui.tr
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
import android.provider.Settings
import com.proscreenrecorder.MainActivity
import com.proscreenrecorder.R

/**
 * Brings the app back after an update that was started inside it. Android only lets an app open
 * itself from the background if it may show over other apps; otherwise a notification is left.
 */
class ReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED || !Updater.takeReopen(context)) return
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Settings.canDrawOverlays(context)) context.startActivity(open)
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("updates", "Updates", NotificationManager.IMPORTANCE_DEFAULT))
        // Also left when opening directly, because some phones block that without saying so.
        manager.notify(
            7,
            Notification.Builder(context, "updates")
                .setSmallIcon(R.drawable.ic_record)
                .setContentTitle(tr("Pro Screen Recorder was updated"))
                .setContentText(tr("Tap to open"))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
    }
}
