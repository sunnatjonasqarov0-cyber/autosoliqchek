package uz.autosoliq.chek

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
    private const val CHANNEL_ID = "autosoliq_channel"

    private val mainHandler = Handler(Looper.getMainLooper())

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

    private fun copyToClipboard(context: Context, url: String) {
        try {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("Soliq Chek", url))
        } catch (_: Exception) {
        }
    }

    fun launchSoliqForCalibration(context: Context): Boolean {
        val soliqApp = SoliqAppFinder.findSoliqApp(context) ?: return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(soliqApp.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return false

        return try {
            context.startActivity(launchIntent)
            OverlayController.startCalibrationOverlay(context)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchSoliqAndRunTest(context: Context): Boolean {
        val soliqApp = SoliqAppFinder.findSoliqApp(context) ?: return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(soliqApp.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return false

        return try {
            context.startActivity(launchIntent)
            scheduleTapAssist(context.applicationContext)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dispatchToSoliq(context: Context, fiscalUrl: String, sourceApp: String) {
        val appCtx = context.applicationContext
        copyToClipboard(appCtx, fiscalUrl)

        val soliqApp = SoliqAppFinder.findSoliqApp(appCtx)
        if (soliqApp == null) {
            showToast(appCtx, "Telefonda Soliq ilovasi topilmadi")
            return
        }

        val launchIntent = appCtx.packageManager.getLaunchIntentForPackage(soliqApp.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return

        val canLaunchFromBackground = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            Settings.canDrawOverlays(appCtx)

        if (canLaunchFromBackground) {
            try {
                appCtx.startActivity(launchIntent)
                scheduleTapAssist(appCtx)
                return
            } catch (_: Exception) {
            }
        }

        showQuickSendNotification(appCtx, fiscalUrl, sourceApp, launchIntent)
    }

    private fun scheduleTapAssist(appCtx: Context) {
        if (!CalibrationStore.isCalibrated(appCtx)) {
            showToast(appCtx, "Chek aniqlandi! Avto-bosish uchun ilovada 3 ta nuqtani sozlang.")
            return
        }

        if (CalibrationStore.isAutoRunWithoutButton(appCtx)) {
            showToast(appCtx, "Chek aniqlandi! 2.5 soniyadan so'ng QR -> Galereya bosiladi...")
            mainHandler.postDelayed({
                ChekAccessibilityService.triggerCalibratedSequence(appCtx)
            }, 2500L)
        } else {
            // PIN/barmoq izi bo'lsa foydalanuvchi ochib olgach, 1 marta yashil tugmani bosadi
            mainHandler.postDelayed({
                OverlayController.showFloatingRunButton(appCtx)
            }, 600L)
        }
    }

    private fun showToast(context: Context, msg: String) {
        mainHandler.post {
            Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show()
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
            .setContentText("Soliq ilovasini ochish uchun bosing")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(fiscalUrl.hashCode(), notification)
    }
}
