package uz.autosoliq.chek

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ChekManager {

    const val SOLIQ_PACKAGE = "uz.soliq.mobile"
    private const val PREFS_NAME = "autosoliq_prefs"
    private const val KEY_SENT_URLS = "sent_urls"
    private const val KEY_LOGS = "chek_logs"
    private const val CHANNEL_ID = "autosoliq_channel"

    // O'zbekiston fiskal chek havolalari (ofd.soliq.uz va ofd.uz, https bilan yoki unsiz)
    private val FISCAL_URL_REGEX = Regex(
        """(?:https?://)?(?:www\.)?(?:ofd\.soliq\.uz|ofd\.uz)/[^\s"'<>]+""",
        RegexOption.IGNORE_CASE
    )

    @Synchronized
    fun processText(
        context: Context,
        rawText: String?,
        sourceApp: String,
        forceResend: Boolean = false
    ): Boolean {
        if (rawText.isNullOrBlank()) return false

        val matches = FISCAL_URL_REGEX
            .findAll(rawText)
            .map { match ->
                val cleaned = match.value.trimEnd('.', ',', ')', ';', ']')
                if (cleaned.startsWith("http://", ignoreCase = true) ||
                    cleaned.startsWith("https://", ignoreCase = true)
                ) {
                    cleaned
                } else {
                    "https://$cleaned"
                }
            }
            .distinct()
            .toList()

        if (matches.isEmpty()) return false

        var anyProcessed = false
        for (url in matches) {
            if (forceResend || !isAlreadyProcessed(context, url)) {
                markAsProcessed(context, url, sourceApp)
                dispatchToSoliq(context, url, sourceApp)
                anyProcessed = true
            }
        }
        return anyProcessed
    }

    private fun isAlreadyProcessed(context: Context, url: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sentSet = prefs.getStringSet(KEY_SENT_URLS, emptySet()) ?: emptySet()
        return sentSet.contains(url)
    }

    private fun markAsProcessed(context: Context, url: String, sourceApp: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updatedSet = (prefs.getStringSet(KEY_SENT_URLS, emptySet()) ?: emptySet()).toMutableSet()
        updatedSet.add(url)

        val time = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        val existingLogs = prefs.getString(KEY_LOGS, "") ?: ""
        val newEntry = "[$time] ($sourceApp)\n$url\n-------------------------\n"

        prefs.edit()
            .putStringSet(KEY_SENT_URLS, updatedSet)
            .putString(KEY_LOGS, (newEntry + existingLogs).take(8000))
            .apply()
    }

    fun getLogs(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LOGS, "Hozircha cheklar topilmadi.") ?: ""
    }

    fun getCount(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_SENT_URLS, emptySet())?.size ?: 0
    }

    fun clearLogs(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LOGS)
            .remove(KEY_SENT_URLS)
            .apply()
    }

    fun dispatchToSoliq(context: Context, fiscalUrl: String, sourceApp: String) {
        val soliqIntent = buildSoliqIntent(context, fiscalUrl)

        val canLaunchDirectly = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            Settings.canDrawOverlays(context)

        if (canLaunchDirectly) {
            try {
                context.startActivity(soliqIntent)
                return
            } catch (_: Exception) {
                // Fon cheklovi bo'lsa, bildirishnoma orqali 1 bosishda ochishga tushadi
            }
        }

        showQuickSendNotification(context, fiscalUrl, sourceApp, soliqIntent)
    }

    private fun buildSoliqIntent(context: Context, fiscalUrl: String): Intent {
        val uri = Uri.parse(fiscalUrl)
        val directSoliq = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(SOLIQ_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return if (directSoliq.resolveActivity(context.packageManager) != null) {
            directSoliq
        } else {
            Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    private fun showQuickSendNotification(
        context: Context,
        fiscalUrl: String,
        sourceApp: String,
        targetIntent: Intent
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yangi Soliq Cheklari",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            fiscalUrl.hashCode(),
            targetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentTitle("Yangi chek topildi ($sourceApp)")
            .setContentText("Soliq ilovasiga yuborish uchun bosing")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(fiscalUrl.hashCode(), notification)
    }
}
