package uz.autosoliq.chek

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusTextView: TextView
    private lateinit var logsTextView: TextView
    private lateinit var manualInput: EditText
    private lateinit var qrWatcherButton: Button
    private lateinit var autoTapButton: Button

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scanAndNotify(uri, "Galereya QR")
        }
    }

    private val mediaPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.any { it } || hasMediaReadPermission()
        if (granted) {
            ScreenshotQrService.start(this)
            Toast.makeText(this, "Skrinshot QR kuzatuvchisi yoqildi", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                this,
                "Avtomatik skrinshot kuzatish uchun rasmlarga ruxsat bering",
                Toast.LENGTH_LONG
            ).show()
        }
        refreshUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        buildUi()
        requestNotificationPermissionIfNeeded()
        handleIncomingShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShare(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 36, 40, 48)
        }

        val title = TextView(this).apply {
            text = "AutoSoliqChek v3 (To'g'ridan-to'g'ri Soliq)"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F766E"))
            setPadding(0, 0, 0, 12)
        }
        root.addView(title)

        statusTextView = TextView(this).apply {
            textSize = 14f
            setPadding(24, 20, 24, 20)
            setBackgroundColor(Color.parseColor("#F1F5F9"))
        }
        root.addView(statusTextView)

        qrWatcherButton = createActionButton("QR Skrinshot kuzatuvchisini YOQISH") {
            toggleQrWatcher()
        }
        root.addView(qrWatcherButton)

        autoTapButton = createActionButton("Soliq ichida QR -> Galereya avto-bosish: YOQILGAN") {
            val next = !ChekManager.isAutoTapEnabled(this)
            ChekManager.setAutoTapEnabled(this, next)
            refreshUi()
        }
        root.addView(autoTapButton)

        root.addView(createActionButton("Soliq ilovasini sinab ochish (QR -> Galereya)") {
            val opened = ChekManager.openSoliqDirectly(this, armAutoAssist = true)
            if (!opened) {
                Toast.makeText(this, "Telefonda Soliq ilovasi topilmadi", Toast.LENGTH_LONG).show()
            }
        })

        root.addView(createActionButton("Galereyadan QR chek rasmini tanlash") {
            pickImageLauncher.launch("image/*")
        })

        root.addView(createActionButton("1. Bildirishnomalarga ruxsat (SMS / Yandex / WB)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })

        root.addView(createActionButton("2. Ekran kuzatuvchisi (Accessibility) ni yoqish") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        root.addView(createActionButton("3. Fonda Soliqni ochish ruxsati (Overlay)") {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        })

        val manualLabel = TextView(this).apply {
            text = "Qo'lda havola tekshirish:"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 24, 0, 8)
        }
        root.addView(manualLabel)

        manualInput = EditText(this).apply {
            hint = "https://ofd.soliq.uz/epi?..."
            maxLines = 2
        }
        root.addView(manualInput)

        root.addView(createActionButton("Soliq ilovasini ochish (havola bilan)") {
            val text = manualInput.text?.toString()
            val ok = ChekManager.processText(this, text, "Qo'lda", forceResend = true)
            if (ok) {
                manualInput.setText("")
                refreshUi()
            } else {
                Toast.makeText(this, "Matnda ofd.soliq.uz havolasi topilmadi", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(createActionButton("Tarixni tozalash") {
            ChekManager.clearLogs(this)
            refreshUi()
            Toast.makeText(this, "Tarix tozalandi", Toast.LENGTH_SHORT).show()
        })

        val historyLabel = TextView(this).apply {
            text = "Aniqlangan cheklar tarixi:"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 24, 0, 8)
        }
        root.addView(historyLabel)

        logsTextView = TextView(this).apply {
            textSize = 13f
            setPadding(0, 4, 0, 24)
        }
        root.addView(logsTextView)

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun toggleQrWatcher() {
        if (ScreenshotQrService.isRunning) {
            ScreenshotQrService.stop(this)
            Toast.makeText(this, "Skrinshot QR kuzatuvchisi o'chirildi", Toast.LENGTH_SHORT).show()
            refreshUi()
            return
        }

        if (hasMediaReadPermission()) {
            ScreenshotQrService.start(this)
            Toast.makeText(this, "Skrinshot QR kuzatuvchisi yoqildi", Toast.LENGTH_SHORT).show()
            refreshUi()
        } else {
            val perms = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                perms.add(Manifest.permission.READ_MEDIA_IMAGES)
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            mediaPermissionLauncher.launch(perms.toTypedArray())
        }
    }

    private fun hasMediaReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    private fun scanAndNotify(uri: Uri, sourceLabel: String) {
        Toast.makeText(this, "QR-kod tekshirilmoqda...", Toast.LENGTH_SHORT).show()
        QrScannerHelper.scanImageUri(
            context = this,
            uri = uri,
            sourceLabel = sourceLabel,
            forceResend = true
        ) { found, error ->
            runOnUiThread {
                when {
                    error != null -> Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                    found -> Toast.makeText(
                        this,
                        "QR aniqlandi! Soliq ilovasi ochilmoqda...",
                        Toast.LENGTH_SHORT
                    ).show()
                    else -> Toast.makeText(
                        this,
                        "Rasmda ofd.soliq.uz QR-kodi topilmadi",
                        Toast.LENGTH_LONG
                    ).show()
                }
                refreshUi()
            }
        }
    }

    private fun createActionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = 14
            layoutParams = params
            setOnClickListener { onClick() }
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return enabled?.contains(packageName) == true
    }

    private fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        return enabled?.contains(packageName) == true
    }

    private fun isOverlayEnabled(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
    }

    private fun refreshUi() {
        val soliqApp = SoliqAppFinder.findSoliqApp(this)
        val soliqStatus = if (soliqApp != null) {
            "${soliqApp.label} (${soliqApp.packageName})"
        } else {
            "TOPILMADI"
        }

        val qrActive = if (ScreenshotQrService.isRunning) "FAOL" else "O'CHIRILGAN"
        val autoTap = if (ChekManager.isAutoTapEnabled(this)) "YOQILGAN" else "O'CHIRILGAN"
        val notif = if (isNotificationListenerEnabled()) "YOQILGAN" else "O'CHIRILGAN"
        val access = if (isAccessibilityEnabled()) "YOQILGAN" else "O'CHIRILGAN"
        val overlay = if (isOverlayEnabled()) "YOQILGAN" else "O'CHIRILGAN"
        val count = ChekManager.getCount(this)

        qrWatcherButton.text = if (ScreenshotQrService.isRunning) {
            "QR Skrinshot kuzatuvchisini O'CHIRISH"
        } else {
            "QR Skrinshot kuzatuvchisini YOQISH"
        }

        autoTapButton.text = "Soliq ichida QR -> Galereya avto-bosish: $autoTap"

        statusTextView.text = buildString {
            append("Holat (v3):\n")
            append("- Soliq ilovasi: $soliqStatus\n")
            append("- Skrinshot QR kuzatuvchisi: $qrActive\n")
            append("- Soliq avto-bosish: $autoTap\n")
            append("- Bildirishnoma kuzatuvchisi: $notif\n")
            append("- Ekran kuzatuvchisi: $access\n")
            append("- Fonda ochish (Overlay): $overlay\n")
            append("- Aniqlangan cheklar soni: $count")
        }

        logsTextView.text = ChekManager.getLogs(this)
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type ?: return

        when {
            mime == "text/plain" -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                val sent = ChekManager.processText(this, sharedText, "Share", forceResend = true)
                if (!sent) {
                    Toast.makeText(this, "Matnda ofd.soliq.uz havolasi topilmadi", Toast.LENGTH_SHORT).show()
                }
                refreshUi()
            }

            mime.startsWith("image/") -> {
                val imageUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (imageUri != null) {
                    scanAndNotify(imageUri, "Share QR")
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
    }
}
