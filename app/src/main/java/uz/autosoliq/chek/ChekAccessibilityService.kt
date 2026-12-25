package uz.autosoliq.chek

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ChekAccessibilityService : AccessibilityService() {

    private var lastScanTime = 0L

    private val qrKeywords = listOf(
        "qr", "skaner", "сканер", "scan", "chekni ro'yxatdan", "сканировать", "chek"
    )

    private val galleryKeywords = listOf(
        "galereya", "галерея", "gallery", "rasm", "фото", "photo", "image", "pick"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val rootNode = rootInActiveWindow ?: return

        // 1-vazifa: Agar Soliq ilovasi ochilgan va AutoAssist faol bo'lsa, QR -> Galereya tugmalarini bosish
        if (SoliqAutoAssist.isActiveFor(pkg)) {
            handleSoliqAutoAssist(rootNode)
            return
        }

        // Soliq ilovasining o'zidan ofd havolalarini qayta skanerlamaymiz
        if (pkg.contains("soliq", ignoreCase = true)) return

        // 2-vazifa: Taksi/marketpleys ilovalaridagi matnli ofd.soliq.uz havolalarini o'qish
        val now = System.currentTimeMillis()
        if (now - lastScanTime < 700L) return
        lastScanTime = now

        val foundText = StringBuilder()
        collectFiscalLinks(rootNode, foundText, depth = 0)

        if (foundText.isNotEmpty()) {
            ChekManager.processText(applicationContext, foundText.toString(), pkg)
        }
    }

    private fun handleSoliqAutoAssist(root: AccessibilityNodeInfo) {
        if (!SoliqAutoAssist.canPerformClickNow()) return

        when (SoliqAutoAssist.stage) {
            SoliqAutoAssist.STAGE_FIND_QR -> {
                val target = findClickableByKeywords(root, qrKeywords, depth = 0)
                if (target != null && performSafeClick(target)) {
                    SoliqAutoAssist.advanceToGalleryStage()
                }
            }

            SoliqAutoAssist.STAGE_FIND_GALLERY -> {
                val target = findClickableByKeywords(root, galleryKeywords, depth = 0)
                if (target != null && performSafeClick(target)) {
                    SoliqAutoAssist.reset()
                }
            }
        }
    }

    private fun findClickableByKeywords(
        node: AccessibilityNodeInfo?,
        keywords: List<String>,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (node == null || depth > 25) return null

        val combined = listOfNotNull(
            node.text?.toString(),
            node.contentDescription?.toString(),
            node.viewIdResourceName
        ).joinToString(" ").lowercase()

        if (combined.isNotBlank() && keywords.any { combined.contains(it) }) {
            val clickable = findClickableAncestor(node)
            if (clickable != null) return clickable
        }

        for (i in 0 until node.childCount) {
            val found = findClickableByKeywords(node.getChild(i), keywords, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var steps = 0
        while (current != null && steps < 5) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            steps++
        }
        return null
    }

    private fun performSafeClick(node: AccessibilityNodeInfo): Boolean {
        return try {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) {
            false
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
        SoliqAutoAssist.reset()
    }
}
