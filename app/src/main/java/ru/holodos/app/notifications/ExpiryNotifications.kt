package ru.holodos.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit
import ru.holodos.app.HolodOSApplication
import ru.holodos.app.MainActivity
import ru.holodos.app.R
import ru.holodos.app.domain.ExpiryAlert
import ru.holodos.app.domain.ExpiryAlertPlanner

object ExpiryNotifications {
    private const val CHANNEL_ID = "expiring_products"
    private const val DAILY_WORK_NAME = "daily_expiry_reminder"
    private const val NOTIFICATION_ID = 404

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_description)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun scheduleDaily(context: Context) {
        val now = ZonedDateTime.now()
        var nextRun = now.withHour(9).withMinute(0).withSecond(0).withNano(0)
        if (!nextRun.isAfter(now)) nextRun = nextRun.plusDays(1)
        val initialDelayMinutes = Duration.between(now, nextRun).toMinutes().coerceAtLeast(1)
        val request = PeriodicWorkRequestBuilder<ExpiryReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DAILY_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    suspend fun showCurrent(context: Context): Boolean {
        val app = context.applicationContext as HolodOSApplication
        val selected = app.getSharedPreferences("alerts",0).getString("db",null) ?: return false
        val stock = if (selected == "demo") app.repository.getPantrySnapshot() else {
            val database = androidx.room.Room.databaseBuilder(app,
                ru.holodos.app.data.local.HolodDatabase::class.java, "$selected.db").build()
            try { ru.holodos.app.data.HolodRepository(database).getPantrySnapshot() }
            finally { database.close() }
        }
        val alert = ExpiryAlertPlanner.choose(stock, LocalDate.now()) ?: return false
        if (!canNotify(context)) return false
        notify(context, alert)
        return true
    }

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, alert: ExpiryAlert) {
        val english = context.resources.configuration.locales[0].language == Locale.ENGLISH.language
        val productName = if (english) alert.product.nameEn else alert.product.name
        val text = when {
            alert.daysLeft < 0 -> context.getString(R.string.notification_expired_body, productName)
            alert.daysLeft == 0L -> context.getString(R.string.notification_today_body, productName)
            alert.daysLeft == 1L -> context.getString(R.string.notification_tomorrow_body, productName)
            else -> context.resources.getQuantityString(
                R.plurals.notification_soon_body,
                alert.daysLeft.toInt(),
                productName,
                alert.daysLeft.toInt(),
            )
        }
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

class ExpiryReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = runCatching {
        ExpiryNotifications.showCurrent(applicationContext)
    }.fold(
        onSuccess = { Result.success() },
        onFailure = { Result.retry() },
    )
}
