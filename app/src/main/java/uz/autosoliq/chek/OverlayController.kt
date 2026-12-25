package uz.autosoliq.chek

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object OverlayController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var panelView: View? = null
    private var targetView: View? = null
    private var playBarView: View? = null
    private var calibrationStep = 1

    fun hideAll(context: Context) {
        mainHandler.post {
            val wm = context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            removeViewSafe(wm, panelView)
            removeViewSafe(wm, targetView)
            removeViewSafe(wm, playBarView)
            panelView = null
            targetView = null
            playBarView = null
        }
    }

    private fun removeViewSafe(wm: WindowManager, view: View?) {
        if (view != null) {
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
    }

    private fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun startCalibrationOverlay(context: Context) {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) {
            mainHandler.post {
                Toast.makeText(
                    appCtx,
                    "Avval 3. Overlay ruxsatini yoqing!",
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }

        mainHandler.post {
            hideAllSync(appCtx)
            calibrationStep = 1
            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            // 1. Suriladigan qizil nishon (crosshair)
            val sizePx = dp(appCtx, 58)
            val target = TextView(appCtx).apply {
                text = "+"
                textSize = 26f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(null, Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#CCDC2626"))
                    setStroke(dp(appCtx, 3), Color.WHITE)
                }
            }

            val dm = appCtx.resources.displayMetrics
            val targetParams = WindowManager.LayoutParams(
                sizePx,
                sizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dm.widthPixels / 2 - sizePx / 2
                y = dm.heightPixels / 2 - sizePx / 2
            }

            var initialX = 0
            var initialY = 0
            var initialTouchX = 0f
            var initialTouchY = 0f

            target.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = targetParams.x
                        initialY = targetParams.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        targetParams.x = initialX + (event.rawX - initialTouchX).toInt()
                        targetParams.y = initialY + (event.rawY - initialTouchY).toInt()
                        try {
                            wm.updateViewLayout(target, targetParams)
                        } catch (_: Exception) {
                        }
                        true
                    }
                    else -> true
                }
            }

            // 2. Yuqori boshqaruv paneli
            val instructionText = TextView(appCtx).apply {
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(0, 0, 0, dp(appCtx, 8))
            }

            val saveBtn = Button(appCtx).apply {
                textSize = 13f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 8).toFloat()
                    setColor(Color.parseColor("#0F766E"))
                }
            }

            val cancelBtn = Button(appCtx).apply {
                text = "Yopish"
                textSize = 13f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 8).toFloat()
                    setColor(Color.parseColor("#475569"))
                }
                setOnClickListener {
                    hideAll(appCtx)
                }
            }

            fun updateStepText() {
                instructionText.text = when (calibrationStep) {
                    1 -> "1/3: Soliq bosh sahifasida qizil (+) ni QR tugmasi ustiga olib borib SAQLASH bosing"
                    2 -> "2/3: Endi QR tugmasini bosing. Skaner ochilgach (+) ni GALEREYA ustiga qo'yib SAQLASH bosing"
                    else -> "3/3: Endi Galereyani oching. (+) ni 1-CHI SKRINSHOT ustiga qo'yib SAQLASH bosing"
                }
                saveBtn.text = "Saqlash ($calibrationStep/3)"
            }

            updateStepText()

            saveBtn.setOnClickListener {
                val loc = IntArray(2)
                target.getLocationOnScreen(loc)
                val cx = loc[0] + target.width / 2f
                val cy = loc[1] + target.height / 2f
                CalibrationStore.savePoint(appCtx, calibrationStep, cx, cy)

                if (calibrationStep < 3) {
                    calibrationStep++
                    updateStepText()
                    Toast.makeText(
                        appCtx,
                        "${calibrationStep - 1}-nuqta saqlandi!",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    hideAll(appCtx)
                    Toast.makeText(
                        appCtx,
                        "Tayyor! Barcha 3 ta nuqta saqlandi.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            val btnRow = LinearLayout(appCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(
                    saveBtn,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f).apply {
                        marginEnd = dp(appCtx, 8)
                    }
                )
                addView(
                    cancelBtn,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
            }

            val panel = LinearLayout(appCtx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(appCtx, 14), dp(appCtx, 12), dp(appCtx, 14), dp(appCtx, 12))
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 12).toFloat()
                    setColor(Color.parseColor("#E60F172A"))
                }
                addView(instructionText)
                addView(btnRow)
            }

            val panelParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(appCtx, 36)
            }

            try {
                wm.addView(panel, panelParams)
                wm.addView(target, targetParams)
                panelView = panel
                targetView = target
            } catch (e: Exception) {
                Toast.makeText(appCtx, "Overlay xatosi: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun showFloatingRunButton(context: Context) {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return

        mainHandler.post {
            hideAllSync(appCtx)
            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val runBtn = Button(appCtx).apply {
                text = "Chekni o'tkazish (QR -> Galereya)"
                textSize = 13f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setPadding(dp(appCtx, 14), dp(appCtx, 8), dp(appCtx, 14), dp(appCtx, 8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 10).toFloat()
                    setColor(Color.parseColor("#0F766E"))
                }
                setOnClickListener {
                    hideAll(appCtx)
                    mainHandler.postDelayed({
                        ChekAccessibilityService.triggerCalibratedSequence(appCtx)
                    }, 300L)
                }
            }

            val closeBtn = Button(appCtx).apply {
                text = "X"
                textSize = 13f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 10).toFloat()
                    setColor(Color.parseColor("#DC2626"))
                }
                setOnClickListener {
                    hideAll(appCtx)
                }
            }

            val bar = LinearLayout(appCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(appCtx, 8), dp(appCtx, 8), dp(appCtx, 8), dp(appCtx, 8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 14).toFloat()
                    setColor(Color.parseColor("#E60F172A"))
                }
                addView(
                    runBtn,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd = dp(appCtx, 6)
                    }
                )
                addView(
                    closeBtn,
                    LinearLayout.LayoutParams(dp(appCtx, 42), LinearLayout.LayoutParams.WRAP_CONTENT)
                )
            }

            val barParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(appCtx, 44)
            }

            try {
                wm.addView(bar, barParams)
                playBarView = bar
            } catch (_: Exception) {
            }
        }
    }

    private fun hideAllSync(appCtx: Context) {
        val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        removeViewSafe(wm, panelView)
        removeViewSafe(wm, targetView)
        removeViewSafe(wm, playBarView)
        panelView = null
        targetView = null
        playBarView = null
    }
}
