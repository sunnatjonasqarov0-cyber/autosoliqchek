package uz.autosoliq.chek

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ChekAccessibilityService : AccessibilityService() {

    private var lastScanTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return

        if (pkg == packageName || pkg == ChekManager.SOLIQ_PACKAGE) return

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
