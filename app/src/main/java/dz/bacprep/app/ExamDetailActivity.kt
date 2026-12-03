package dz.bacprep.app

import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView

/**
 * تفاصيل الموضوع: فتح الموضوع / الحل النموذجي، التنزيل للأوفلاين، المفضلة، تمت الدراسة.
 * «فتح» يفتح العارض المدمج فوراً دائماً — والعارض ينزّل الملف ذاتياً إن لم يكن
 * محمّلاً ثم يعرضه داخل التطبيق. زر التنزيل للأوفلاين يحفظ نسخاً عبر مدير النظام.
 */
class ExamDetailActivity : Activity() {

    private var exam: Exam? = null

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                refreshStatus()
                Ui.toast(this@ExamDetailActivity, getString(R.string.download_complete))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)

        Ui.padInsets(findViewById(R.id.toolbar), top = true)

        val examId = intent.getStringExtra("examId") ?: ""
        exam = Repository.examById(examId)
        val ex = exam
        if (ex == null) { finish(); return }

        findViewById<TextView>(R.id.toolbar_title).text =
            Repository.subjectName(ex.streamId, ex.subjectId)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        val tvIcon = findViewById<TextView>(R.id.tv_detail_emoji)
        val icon = Repository.subjectIcon(ex.streamId, ex.subjectId)
        if (icon.isNotBlank()) IconUtil.apply(tvIcon, icon) else tvIcon.text = "📄"
        findViewById<TextView>(R.id.tv_detail_title).text =
            "موضوع ${Repository.subjectName(ex.streamId, ex.subjectId)} — بكالوريا ${ex.year}"
        findViewById<TextView>(R.id.tv_detail_meta).text =
            "${Repository.streamName(ex.streamId)} • دورة ${ex.session} • ${ex.year}"

        findViewById<Button>(R.id.btn_open_exam).setOnClickListener { openExam(false) }
        findViewById<Button>(R.id.btn_open_solution).setOnClickListener { openExam(true) }
        findViewById<Button>(R.id.btn_download).setOnClickListener { downloadBoth() }
        findViewById<Button>(R.id.btn_done).setOnClickListener {
            val added = Prefs.toggleDone(ex.id)
            Ui.toast(this, if (added) getString(R.string.marked_done) else "أُزيلت العلامة")
            refreshStatus()
        }
        findViewById<Button>(R.id.btn_open_external).setOnClickListener {
            val f = Downloader.examFile(this, ex, false)
            if (f.exists()) Downloader.openExternal(this, f)
            else openExam(false)
        }
        findViewById<Button>(R.id.btn_share).setOnClickListener {
            val f = Downloader.examFile(this, ex, false)
            if (f.exists()) {
                Downloader.share(this, f,
                    "موضوع ${Repository.subjectName(ex.streamId, ex.subjectId)} — بكالوريا ${ex.year} ${ex.session}")
            } else {
                Ui.toast(this, "نزّل الموضوع أولاً لمشاركته")
            }
        }

        refreshStatus()
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(downloadReceiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(downloadReceiver)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun hasAnyUrl(): Boolean {
        val ex = exam ?: return false
        return ex.pdfUrl.isNotBlank() || ex.solutionUrl.isNotBlank()
    }

    private fun titleFor(solution: Boolean): String {
        val ex = exam ?: return ""
        return if (solution)
            "الحل — ${Repository.subjectName(ex.streamId, ex.subjectId)} ${ex.year}"
        else
            "موضوع ${Repository.subjectName(ex.streamId, ex.subjectId)} ${ex.year}"
    }

    /** يفتح العارض المدمج فوراً — يعرض النسخة المحلية أو ينزّل داخل العارض ثم يعرض */
    private fun openExam(solution: Boolean) {
        val ex = exam ?: return
        val url = if (solution) ex.solutionUrl else ex.pdfUrl
        val f = Downloader.examFile(this, ex, solution)
        if (f.exists() || url.isNotBlank()) {
            Downloader.openInApp(this, f, titleFor(solution), url)
        } else {
            Ui.toast(this, getString(R.string.not_available))
        }
    }

    private fun downloadBoth() {
        val ex = exam ?: return
        var started = 0
        var copied = 0
        // الملفات المضمّنة داخل التطبيق تُنسخ محلياً فوراً دون إنترنت
        if (!Downloader.examFile(this, ex, false).exists() && Downloader.copyFromAssets(this, ex, false)) copied++
        if (!Downloader.examFile(this, ex, true).exists() && Downloader.copyFromAssets(this, ex, true)) copied++
        // ما ليس مضمّناً يُنزَّل عبر مدير النظام
        if (!Downloader.examFile(this, ex, false).exists() && ex.pdfUrl.isNotBlank()) {
            if (Downloader.enqueue(this, ex, false, ex.pdfUrl)) started++
        }
        if (!Downloader.examFile(this, ex, true).exists() && ex.solutionUrl.isNotBlank()) {
            if (Downloader.enqueue(this, ex, true, ex.solutionUrl)) started++
        }
        when {
            started > 0 -> Ui.toast(this, getString(R.string.downloading))
            copied > 0 || Downloader.examFile(this, ex, false).exists() || Downloader.examFile(this, ex, true).exists()
                -> Ui.toast(this, getString(R.string.downloaded_offline))
            else -> Ui.toast(this, getString(R.string.not_available))
        }
        refreshStatus()
    }

    private fun refreshStatus() {
        val ex = exam ?: return
        val tv = findViewById<TextView>(R.id.tv_detail_status)
        val examLocal = Downloader.examFile(this, ex, false).exists()
        val solLocal = Downloader.examFile(this, ex, true).exists()
        val btnDone = findViewById<Button>(R.id.btn_done)
        if (Prefs.isDone(ex.id)) {
            btnDone.text = getString(R.string.marked_done)
            btnDone.setTextColor(getColorCompat(R.attr.iconSub))
        } else {
            btnDone.text = getString(R.string.mark_done)
            btnDone.setTextColor(getColorCompat(R.attr.textMain))
        }
        when {
            examLocal && solLocal -> {
                tv.text = getString(R.string.downloaded_offline)
                tv.setTextColor(getColorCompat(R.attr.iconSub))
            }
            examLocal || solLocal -> {
                tv.text = "متوفر جزئياً دون اتصال"
                tv.setTextColor(getColorCompat(R.attr.iconSub))
            }
            else -> {
                tv.text = if (hasAnyUrl()) "يتطلب اتصالاً بالإنترنت لأول تحميل فقط"
                          else getString(R.string.not_available)
                tv.setTextColor(Color.GRAY)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getColorCompat(attr: Int): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }
}
