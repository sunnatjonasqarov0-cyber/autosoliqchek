package uz.autosoliq.chek

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ChekManager {

    private const val PREFS_NAME = "autosoliq_prefs"
    private const val KEY_SENT_URLS = "sent_urls"
    private const val KEY_LOGS = "chek_logs"
    private const val KEY_AUTO_TAP = "auto_tap_soliq"
    private const val CHANNEL_ID = "autosoliq_channel"

    private val FISCAL_URL_REGEX = Regex(
        """(?:https?://)?(?:www\.)?(?:ofd\.soliq\.uz|ofd\.uz)/[^\s"'<>]+""",
        RegexOption.IGNORE_CASE
    )

    fun isAutoTapEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_AUTO_TAP, true)
    }

    fun setAutoTapEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_TAP, enabled)
            .apply()
    }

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

    private fun copyToClipboard(context: Context, url: String) {
        try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Soliq Chek", url))
        } catch (_: Exception) {
            // Fon rejimida clipboard cheklangan bo'lsa e'tiborsiz qoldiramiz
        }
    }

    fun openSoliqDirectly(context: Context, armAutoAssist: Boolean): Boolean {
        val soliqApp = SoliqAppFinder.findSoliqApp(context) ?: return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(soliqApp.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return false

        if (armAutoAssist && isAutoTapEnabled(context)) {
            SoliqAutoAssist.arm(soliqApp.packageName)
        }

        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dispatchToSoliq(context: Context, fiscalUrl: String, sourceApp: String) {
        copyToClipboard(context, fiscalUrl)

        val soliqApp = SoliqAppFinder.findSoliqApp(context)
        if (soliqApp == null) {
            showToast(context, "Telefonda Soliq ilovasi topilmadi")
            return
        }

        // 1-urinish: Soliq ilovasining o'zi ofd.soliq.uz havolasini to'g'ridan-to'g'ri qabul qilsa
        val directUrlIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fiscalUrl)).apply {
            setPackage(soliqApp.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val targetIntent: Intent
        val usesDirectLaunch: Boolean

        if (directUrlIntent.resolveActivity(context.packageManager) != null) {
            targetIntent = directUrlIntent
            usesDirectLaunch = false
        } else {
            // Brauzerni EMAS, to'g'ridan-to'g'ri Soliq ilovasining o'zini ochamiz!
            targetIntent = context.packageManager.getLaunchIntentForPackage(soliqApp.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            } ?: return
            usesDirectLaunch = true
        }

        if (usesDirectLaunch && isAutoTapEnabled(context)) {
            SoliqAutoAssist.arm(soliqApp.packageName)
        }

        val canLaunchFromBackground = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            Settings.canDrawOverlays(context)

        if (canLaunchFromBackground) {
            try {
                context.startActivity(targetIntent)
                if (usesDirectLaunch) {
                    showToast(
                        context,
                        "Chek aniqlandi! Soliq -> QR skaner -> Galereyadan so'nggi skrinshotni tanlang"
                    )
                }
                return
            } catch (_: Exception) {
                // Tizim fon ochishni bloklasa, bildirishnoma chiqaramiz
            }
        }

        showQuickSendNotification(context, fiscalUrl, sourceApp, targetIntent, usesDirectLaunch)
    }

    private fun showToast(context: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun showQuickSendNotification(
        context: Context,
        fiscalUrl: String,
        sourceApp: String,
        targetIntent: Intent,
        usesDirectLaunch: Boolean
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

        val bodyText = if (usesDirectLaunch) {
            "Soliq ilovasini ochib, QR -> Galereyadan so'nggi skrinshotni tanlang"
        } else {
            "Soliq ilovasiga yuborish uchun bosing"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentTitle("Yangi chek topildi ($sourceApp)")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(fiscalUrl.hashCode(), notification)
    }
}
