package uz.autosoliq.chek

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class ChekAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ChekAccessibilityService? = null
            private set

        private val mainHandler = Handler(Looper.getMainLooper())

        fun triggerCalibratedSequence(context: Context) {
            val appCtx = context.applicationContext
            val svc = instance
            if (svc == null) {
                mainHandler.post {
                    Toast.makeText(
                        appCtx,
                        "2. Ekran kuzatuvchisi (Accessibility) o'chirilgan! Ilovadan yoqing.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                return
            }

            val points = CalibrationStore.getAllPoints(appCtx)
            if (points == null) {
                mainHandler.post {
                    Toast.makeText(
                        appCtx,
                        "Avval AutoSoliqChek da 3 ta nuqtani sozlang!",
                        Toast.LENGTH_LONG
                    ).show()
                }
                return
            }

            // 1-nuqta: QR tugmasi (darhol)
            svc.performTap(points[0].x, points[0].y)

            // 2-nuqta: Galereya belgisi (1.7 soniya o'tgach)
            mainHandler.postDelayed({
                instance?.performTap(points[1].x, points[1].y)
            }, 1700L)

            // 3-nuqta: 1-chi skrinshot (3.5 soniya o'tgach)
            mainHandler.postDelayed({
                instance?.performTap(points[2].x, points[2].y)
            }, 3500L)
        }
    }

    private var lastScanTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun performTap(x: Float, y: Float) {
        val path = Path().apply {
            moveTo(x, y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 70L)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()
        dispatchGesture(gesture, null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg.contains("soliq", ignoreCase = true)) return

        val now = System.currentTimeMillis()
        if (now - lastScanTime < 700L) return
        lastScanTime = now

        val rootNode = rootInActiveWindow ?: return
        val foundText = StringBuilder()
        collectFiscalLinks(rootNode, foundText, depth = 0)

        if (foundText.isNotEmpty()) {
            ChekManager.processText(applicationContext, foundText.toString(), pkg)
        }
    }

    private fun collectFiscalLinks(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 25) return

        val text = node.text?.toString()
        if (!text.isNullOrBlank() &&
            (text.contains("ofd.soliq.uz", ignoreCase = true) || text.contains("ofd.uz", ignoreCase = true))
        ) {
            sb.append(text).append('\n')
        }

        val desc = node.contentDescription?.toString()
        if (!desc.isNullOrBlank() &&
            (desc.contains("ofd.soliq.uz", ignoreCase = true) || desc.contains("ofd.uz", ignoreCase = true))
        ) {
            sb.append(desc).append('\n')
        }

        for (i in 0 until node.childCount) {
            collectFiscalLinks(node.getChild(i), sb, depth + 1)
        }
    }

    override fun onInterrupt() {
        // Servis to'xtatilganda qo'shimcha amal shart emas
    }
}
