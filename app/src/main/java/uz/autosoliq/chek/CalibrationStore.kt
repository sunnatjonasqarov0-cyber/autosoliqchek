package uz.autosoliq.chek

import android.content.Context

data class TapPoint(val x: Float, val y: Float)

object CalibrationStore {

    private const val PREFS_NAME = "autosoliq_calibration"
    private const val KEY_AUTO_RUN = "auto_run_without_button"

    fun savePoint(context: Context, stepIndex: Int, x: Float, y: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat("pt_${stepIndex}_x", x)
            .putFloat("pt_${stepIndex}_y", y)
            .putBoolean("pt_${stepIndex}_set", true)
            .apply()
    }

    fun getPoint(context: Context, stepIndex: Int): TapPoint? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("pt_${stepIndex}_set", false)) return null
        val x = prefs.getFloat("pt_${stepIndex}_x", -1f)
        val y = prefs.getFloat("pt_${stepIndex}_y", -1f)
        if (x < 0f || y < 0f) return null
        return TapPoint(x, y)
    }

    fun getAllPoints(context: Context): List<TapPoint>? {
        val p1 = getPoint(context, 1) ?: return null
        val p2 = getPoint(context, 2) ?: return null
        val p3 = getPoint(context, 3) ?: return null
        return listOf(p1, p2, p3)
    }

    fun isCalibrated(context: Context): Boolean = getAllPoints(context) != null

    fun clearCalibration(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val autoRun = prefs.getBoolean(KEY_AUTO_RUN, false)
        prefs.edit()
            .clear()
            .putBoolean(KEY_AUTO_RUN, autoRun)
            .apply()
    }

    fun isAutoRunWithoutButton(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_RUN, false)
    }

    fun setAutoRunWithoutButton(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_RUN, enabled)
            .apply()
    }
}
