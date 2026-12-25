package uz.autosoliq.chek

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import androidx.core.app.NotificationCompat

class ScreenshotQrService : Service() {

    companion object {
        private const val SERVICE_CHANNEL_ID = "autosoliq_qr_watcher"
        private const val SERVICE_NOTIF_ID = 2001
        private const val PREFS_NAME = "autosoliq_qr_prefs"
        private const val KEY_LAST_IMAGE_ID = "last_scanned_image_id"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, ScreenshotQrService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ScreenshotQrService::class.java))
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaObserver: ContentObserver? = null
    private val scanRunnable = Runnable { checkLatestImage() }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        startForegroundNotification()
        registerMediaObserver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacks(scanRunnable)
        mediaObserver?.let { contentResolver.unregisterContentObserver(it) }
        mediaObserver = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "QR Skrinshot Kuzatuvchisi",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("AutoSoliqChek QR kuzatuvchisi faol")
            .setContentText("Chekni skrinshot qilsangiz, QR-kod avtomatik Soliqqa yuboriladi")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                SERVICE_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(SERVICE_NOTIF_ID, notification)
        }
    }

    private fun registerMediaObserver() {
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                // Rasm diskka to'liq yozilib bo'lishi uchun 900 ms kutamiz
                mainHandler.removeCallbacks(scanRunnable)
                mainHandler.postDelayed(scanRunnable, 900L)
            }
        }
        mediaObserver = observer
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
    }

    private fun checkLatestImage() {
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.IS_PENDING
            )
        } else {
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_ADDED
            )
        }

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        try {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return

                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

                val imageId = cursor.getLong(idIdx)
                val dateAddedSec = cursor.getLong(dateIdx)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val pendingIdx = cursor.getColumnIndex(MediaStore.Images.Media.IS_PENDING)
                    if (pendingIdx >= 0 && cursor.getInt(pendingIdx) == 1) {
                        // Hali yozilmoqda — 1 soniyadan keyin qayta tekshiramiz
                        mainHandler.postDelayed(scanRunnable, 1000L)
                        return
                    }
                }

                // Faqat so'nggi 25 soniyada olingan yangi skrinshot/rasmlarni tekshiramiz
                val nowSec = System.currentTimeMillis() / 1000L
                if (nowSec - dateAddedSec > 25L) return

                val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val lastId = prefs.getLong(KEY_LAST_IMAGE_ID, -1L)
                if (imageId == lastId) return

                prefs.edit().putLong(KEY_LAST_IMAGE_ID, imageId).apply()

                val imageUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    imageId
                )

                QrScannerHelper.scanImageUri(
                    context = applicationContext,
                    uri = imageUri,
                    sourceLabel = "Skrinshot QR",
                    forceResend = false
                )
            }
        } catch (_: SecurityException) {
            // Galereya ruxsati berilmagan
        } catch (_: Exception) {
            // Boshqa kutilmagan xato
        }
    }
}
