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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusTextView: TextView
    private lateinit var logsTextView: TextView
    private lateinit var manualInput: EditText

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
            text = "AutoSoliqChek"
            textSize = 22f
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
            text = "Qo'lda tekshirish (havolani joylang):"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 28, 0, 8)
        }
        root.addView(manualLabel)

        manualInput = EditText(this).apply {
            hint = "https://ofd.soliq.uz/epi?..."
            maxLines = 2
        }
        root.addView(manualInput)

        root.addView(createActionButton("Soliq ilovasiga yuborish") {
            val text = manualInput.text?.toString()
            val ok = ChekManager.processText(this, text, "Qo'lda", forceResend = true)
            if (ok) {
                manualInput.setText("")
                Toast.makeText(this, "Chek Soliq ilovasiga yuborildi", Toast.LENGTH_SHORT).show()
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
            text = "Yuborilgan cheklar tarixi:"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 28, 0, 8)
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

    private fun createActionButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = 16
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
        val notif = if (isNotificationListenerEnabled()) "YOQILGAN" else "O'CHIRILGAN"
        val access = if (isAccessibilityEnabled()) "YOQILGAN" else "O'CHIRILGAN"
        val overlay = if (isOverlayEnabled()) "YOQILGAN" else "O'CHIRILGAN"
        val count = ChekManager.getCount(this)

        statusTextView.text = buildString {
            append("Holat:\n")
            append("- Bildirishnoma kuzatuvchisi: $notif\n")
            append("- Ekran kuzatuvchisi: $access\n")
            append("- Fonda ochish (Overlay): $overlay\n")
            append("- Yuborilgan cheklar soni: $count")
        }

        logsTextView.text = ChekManager.getLogs(this)
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val sent = ChekManager.processText(this, sharedText, "Share", forceResend = true)
            if (sent) {
                Toast.makeText(this, "Chek Soliq ilovasiga yuborildi", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Matnda ofd.soliq.uz havolasi topilmadi", Toast.LENGTH_SHORT).show()
            }
            refreshUi()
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
