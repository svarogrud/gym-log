package app.gymlog.wear

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Кінець відпочинку: вібрація й сповіщення, навіть коли екран вимкнено. */
class RestReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Rest.buzz(ctx)
        Rest.notifyDone(ctx, intent.getStringExtra("t") ?: "Rest is over")
    }
}

object Rest {
    private const val CH = "rest"
    private const val REQ = 7

    private fun pi(ctx: Context, text: String = ""): PendingIntent {
        val i = Intent(ctx, RestReceiver::class.java).putExtra("t", text)
        return PendingIntent.getBroadcast(ctx, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Запланувати вібрацію на кінець відпочинку (або прибрати, якщо end = 0). */
    fun schedule(ctx: Context, end: Long, text: String) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pi(ctx))
        if (end <= System.currentTimeMillis()) return
        val p = pi(ctx, text)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, p)
    }

    fun buzz(ctx: Context) {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31)
            ctx.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
        val eff = VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1)
        if (Build.VERSION.SDK_INT >= 33) v.vibrate(eff, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") v.vibrate(eff, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    fun notifyDone(ctx: Context, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) {
            val ch = NotificationChannel(CH, "Rest", NotificationManager.IMPORTANCE_HIGH)
            ch.enableVibration(true)
            nm.createNotificationChannel(ch)
        }
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val n = android.app.Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(android.app.Notification.CATEGORY_ALARM)
            .build()
        try { nm.notify(1, n) } catch (_: SecurityException) {}
    }

    fun clearNotice(ctx: Context) { ctx.getSystemService(NotificationManager::class.java).cancel(1) }
}
