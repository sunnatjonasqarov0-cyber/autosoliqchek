package uz.autosoliq.chek

import android.content.Context
import android.content.pm.PackageManager

data class SoliqAppInfo(
    val packageName: String,
    val label: String
)

object SoliqAppFinder {

    private val KNOWN_PACKAGES = listOf(
        "uz.soliq.mobile",
        "uz.soliq.soliqservis",
        "uz.soliq.my"
    )

    fun findSoliqApp(context: Context): SoliqAppInfo? {
        val pm = context.packageManager

        // 1. Avval ma'lum paket nomlarini tekshiramiz
        for (pkg in KNOWN_PACKAGES) {
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) {
                    "Soliq"
                }
                return SoliqAppInfo(pkg, label)
            }
        }

        // 2. Aks holda o'rnatilgan ilovalar orasidan nomi yoki paketida "soliq" borini topamiz
        val candidates = mutableListOf<SoliqAppInfo>()
        try {
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            for (app in apps) {
                val pkg = app.packageName ?: continue
                if (pkg == context.packageName) continue
                if (pm.getLaunchIntentForPackage(pkg) == null) continue

                val label = try {
                    pm.getApplicationLabel(app).toString()
                } catch (_: Exception) {
                    ""
                }

                val matchPkg = pkg.contains("soliq", ignoreCase = true)
                val matchLabel = label.contains("soliq", ignoreCase = true)
                if (matchPkg || matchLabel) {
                    candidates.add(SoliqAppInfo(pkg, label.ifBlank { pkg }))
                }
            }
        } catch (_: Exception) {
            return null
        }

        if (candidates.isEmpty()) return null

        // Eng aniq "Soliq" nomli ilovani birinchi o'ringa qo'yamiz
        return candidates.minByOrNull { info ->
            when {
                info.label.equals("Soliq", ignoreCase = true) -> 0
                info.packageName.contains("uz.soliq", ignoreCase = true) -> 1
                else -> 2 + info.label.length
            }
        }
    }
}
