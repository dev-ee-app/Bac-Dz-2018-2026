package dz.bacprep.app

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.View
import android.widget.Button
import android.widget.TextView
import java.util.Locale

/**
 * مؤقّت بومودورو: جلسة تركيز (25 أو 50 دقيقة) ثم استراحة (5 أو 10 دقائق)،
 * مع دائرة تقدم مرسومة مخصصاً واهتزاز عند الانتهاء.
 */
class PomodoroActivity : Activity() {

    private var workMinutes = 25
    private var breakMinutes = 5

    private var timer: CountDownTimer? = null
    private var running = false
    private var inBreak = false
    private var remainingMs = 0L
    private var totalMs = 0L

    private lateinit var progressView: CircleProgressView
    private lateinit var tvTime: TextView
    private lateinit var tvMode: TextView
    private lateinit var tvCycles: TextView
    private lateinit var btnStart: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pomodoro)

        Ui.padInsets(findViewById(R.id.toolbar), top = true)

        findViewById<TextView>(R.id.toolbar_title).text = getString(R.string.pomodoro_title)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        progressView = findViewById(R.id.progress_view)
        tvTime = findViewById(R.id.tv_pomo_time)
        tvMode = findViewById(R.id.tv_pomo_mode)
        tvCycles = findViewById(R.id.tv_pomo_cycles)
        btnStart = findViewById(R.id.btn_pomo_start)

        findViewById<TextView>(R.id.chip_25).setOnClickListener {
            workMinutes = 25; breakMinutes = 5
            setChip(true)
            resetTimer()
        }
        findViewById<TextView>(R.id.chip_50).setOnClickListener {
            workMinutes = 50; breakMinutes = 10
            setChip(false)
            resetTimer()
        }

        btnStart.setOnClickListener { if (running) pause() else start() }
        findViewById<Button>(R.id.btn_pomo_reset).setOnClickListener { resetTimer() }

        setChip(true)
        resetTimer()
    }

    override fun onResume() {
        super.onResume()
        refreshCycles()
    }

    private fun setChip(is25: Boolean) {
        val c25 = findViewById<TextView>(R.id.chip_25)
        val c50 = findViewById<TextView>(R.id.chip_50)
        if (is25) {
            c25.background = getDrawable(R.drawable.bg_chip_selected)
            c25.setTextColor(Color.WHITE)
            c50.background = getDrawable(R.drawable.bg_chip)
            c50.setTextColor(getColorCompat(R.attr.textMain))
        } else {
            c50.background = getDrawable(R.drawable.bg_chip_selected)
            c50.setTextColor(Color.WHITE)
            c25.background = getDrawable(R.drawable.bg_chip)
            c25.setTextColor(getColorCompat(R.attr.textMain))
        }
    }

    private fun start() {
        if (remainingMs <= 0) remainingMs = totalMs
        timer = object : CountDownTimer(remainingMs, 500) {
            override fun onTick(msLeft: Long) {
                remainingMs = msLeft
                updateDisplay()
            }
            override fun onFinish() {
                remainingMs = 0
                running = false
                vibrate()
                if (!inBreak) {
                    Prefs.addPomodoroCycle()
                    refreshCycles()
                    inBreak = true
                    Ui.toast(this@PomodoroActivity, getString(R.string.pomodoro_completed))
                    totalMs = breakMinutes * 60_000L
                } else {
                    inBreak = false
                    totalMs = workMinutes * 60_000L
                }
                remainingMs = totalMs
                updateDisplay()
                btnStart.text = getString(R.string.pomodoro_start)
                progressView.progress = 1f
            }
        }.start()
        running = true
        btnStart.text = getString(R.string.pomodoro_pause)
    }

    private fun pause() {
        timer?.cancel()
        running = false
        btnStart.text = getString(R.string.pomodoro_start)
    }

    private fun resetTimer() {
        timer?.cancel()
        running = false
        inBreak = false
        totalMs = workMinutes * 60_000L
        remainingMs = totalMs
        tvMode.text = getString(R.string.pomodoro_mode_work)
        btnStart.text = getString(R.string.pomodoro_start)
        updateDisplay()
    }

    private fun updateDisplay() {
        val secs = remainingMs / 1000
        val m = secs / 60
        val s = secs % 60
        tvTime.text = String.format(Locale.US, "%02d:%02d", m, s)
        tvMode.text = getString(if (inBreak) R.string.pomodoro_mode_break else R.string.pomodoro_mode_work)
        if (totalMs > 0) progressView.progress = remainingMs.toFloat() / totalMs
    }

    private fun refreshCycles() {
        tvCycles.text = getString(R.string.pomodoro_cycles, Prefs.pomodoroCycles())
    }

    private fun vibrate() {
        try {
            val vibrator: Vibrator =
                if (Build.VERSION.SDK_INT >= 31) {
                    val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(600, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(600)
            }
        } catch (_: Exception) { }
    }

    @Suppress("DEPRECATION")
    private fun getColorCompat(attr: Int): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }
}

/** دائرة تقدم مخصصة (بدون مكتبات خارجية) */
class CircleProgressView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    var progress: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = resources.displayMetrics.density * 12f
        trackPaint.strokeWidth = stroke
        progressPaint.strokeWidth = stroke
        trackPaint.color = 0x268A94A6.toInt()
        // لون التقدم: أزرق أساسي (متوافق مع الثيمين)
        progressPaint.color = 0xFF1E5AF0.toInt()

        val half = stroke / 2f + resources.displayMetrics.density * 2f
        val rect = RectF(half, half, width - half, height - half)
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        canvas.drawArc(rect, -90f, 360f * progress, false, progressPaint)
    }
}
