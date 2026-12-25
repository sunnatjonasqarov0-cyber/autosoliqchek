package uz.autosoliq.chek

object SoliqAutoAssist {

    const val STAGE_IDLE = 0
    const val STAGE_FIND_QR = 1
    const val STAGE_FIND_GALLERY = 2

    @Volatile
    var targetPackage: String? = null
        private set

    @Volatile
    var stage: Int = STAGE_IDLE
        private set

    @Volatile
    private var expiresAtMs: Long = 0L

    @Volatile
    private var lastActionMs: Long = 0L

    fun arm(soliqPackage: String, durationMs: Long = 25_000L) {
        targetPackage = soliqPackage
        stage = STAGE_FIND_QR
        expiresAtMs = System.currentTimeMillis() + durationMs
        lastActionMs = 0L
    }

    fun isActiveFor(pkg: String): Boolean {
        if (stage == STAGE_IDLE || targetPackage == null) return false
        if (System.currentTimeMillis() > expiresAtMs) {
            reset()
            return false
        }
        return pkg == targetPackage
    }

    fun canPerformClickNow(cooldownMs: Long = 1300L): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastActionMs < cooldownMs) return false
        lastActionMs = now
        return true
    }

    fun advanceToGalleryStage() {
        stage = STAGE_FIND_GALLERY
    }

    fun reset() {
        targetPackage = null
        stage = STAGE_IDLE
        expiresAtMs = 0L
    }
}
