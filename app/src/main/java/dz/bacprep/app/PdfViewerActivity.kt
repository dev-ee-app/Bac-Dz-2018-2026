package dz.bacprep.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * عارض PDF مدمج (PdfRenderer) مع تكبير/تصغير وتنقل بين الصفحات بالسحب أو الأزرار.
 * ذاتي التنزيل: إن لم يكن الملف محمّلاً ينزّله هنا مباشرة ثم يعرضه —
 * فالضغط على «فتح» يفتح هذه الشاشة فوراً دائماً، والمعاينة داخل التطبيق.
 */
class PdfViewerActivity : Activity() {

    private var pfd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var pageCount = 0
    private var pageIndex = 0
    private var zoom = 1.0f
    private var retriedOnce = false

    private val rendering = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var ivPage: ImageView
    private lateinit var tvLoading: TextView
    private lateinit var tvIndicator: TextView
    private var filePath: String = ""
    private var fileTitle: String = ""
    private var fileUrl: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pdf_viewer)

        filePath = intent.getStringExtra("path") ?: ""
        fileTitle = intent.getStringExtra("title") ?: ""
        fileUrl = intent.getStringExtra("url") ?: ""
        if (filePath.isBlank()) { finish(); return }

        findViewById<TextView>(R.id.toolbar_title).text = fileTitle
        findViewById<TextView>(R.id.toolbar_title).isSingleLine = true
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        ivPage = findViewById(R.id.iv_page)
        tvLoading = findViewById(R.id.tv_loading)
        tvIndicator = findViewById(R.id.tv_page_indicator)

        val btnAction = findViewById<android.widget.ImageButton>(R.id.btn_action)
        btnAction.visibility = View.VISIBLE
        btnAction.setImageResource(R.drawable.ic_share)
        btnAction.imageTintList = android.content.res.ColorStateList.valueOf(getColorCompat(R.attr.textMain))
        btnAction.setOnClickListener {
            val f = File(filePath)
            if (f.exists()) Downloader.share(this, f, fileTitle)
        }

        findViewById<TextView>(R.id.btn_prev).setOnClickListener { goTo(pageIndex - 1) }
        findViewById<TextView>(R.id.btn_next).setOnClickListener { goTo(pageIndex + 1) }
        findViewById<View>(R.id.btn_zoom_in).setOnClickListener { setZoom(zoom + 0.5f) }
        findViewById<View>(R.id.btn_zoom_out).setOnClickListener { setZoom(zoom - 0.5f) }

        // تنقّل بالسحب الأفقي: سحب لليسار = الصفحة التالية، لليمين = السابقة
        val detector = android.view.GestureDetector(this,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: android.view.MotionEvent?, e2: android.view.MotionEvent,
                    velocityX: Float, velocityY: Float
                ): Boolean {
                    if (e1 == null) return false
                    val dx = e2.x - e1.x
                    if (kotlin.math.abs(dx) > 90 && kotlin.math.abs(dx) > kotlin.math.abs(e2.y - e1.y)) {
                        if (dx < 0) goTo(pageIndex + 1) else goTo(pageIndex - 1)
                        return true
                    }
                    return false
                }
            })
        ivPage.setOnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            true
        }

        start()
    }

    // ---------- التحميل والفتح ----------

    private fun isPdf(f: File): Boolean = try {
        f.inputStream().use { inp ->
            val h = ByteArray(5)
            inp.read(h) == 5 && String(h) == "%PDF-"
        }
    } catch (_: Exception) { false }

    private fun start() {
        val f = File(filePath)
        if (f.exists() && f.length() > 0 && isPdf(f)) {
            openDocument()
        } else if (Downloader.copyFromAssets(this, f.name, f) && isPdf(f)) {
            // الملف مضمّن داخل التطبيق — يُفتح فوراً دون إنترنت
            openDocument()
        } else if (fileUrl.isNotBlank()) {
            downloadThenOpen()
        } else {
            showError(Downloader.FetchResult(false))
        }
    }

    /** تنزيل داخل العارض: مسار مباشر أولاً ثم مدير النظام كبديل — ثم فتح الصفحة */
    private fun downloadThenOpen() {
        val f = File(filePath)
        f.delete() // إزالة أي نسخة تالفة سابقة
        tvLoading.visibility = View.VISIBLE
        tvLoading.text = getString(R.string.loading_pdf)
        tvLoading.setOnClickListener(null)
        ivPage.visibility = View.GONE
        Thread {
            var res = Downloader.fetchDirect(fileUrl, f) { pct ->
                handler.post {
                    tvLoading.text = getString(R.string.loading_pdf_pct, pct)
                }
            }
            var ok = res.ok && isPdf(f)
            // مسار بديل 1: مدير النظام (مكدس مختلف) مع متابعة الحالة داخل العارض
            if (!ok) {
                handler.post { tvLoading.text = getString(R.string.loading_pdf) }
                val id = Downloader.enqueueUrl(this@PdfViewerActivity, fileUrl, fileTitle, f)
                if (id != null) ok = pollSystemDownload(id, f)
            }
            // مسار بديل 2: مرآة jsDelivr CDN لخادم raw.githubusercontent (إن كان محجوباً من الشبكة)
            if (!ok && fileUrl.startsWith("https://raw.githubusercontent.com/")) {
                handler.post { tvLoading.text = getString(R.string.loading_pdf) }
                val mirror = fileUrl.replace(
                    "https://raw.githubusercontent.com/dev-ee-app/bac-dz/main/",
                    "https://cdn.jsdelivr.net/gh/dev-ee-app/bac-dz@main/")
                res = Downloader.fetchDirect(mirror, f) { pct ->
                    handler.post { tvLoading.text = getString(R.string.loading_pdf_pct, pct) }
                }
                ok = res.ok && isPdf(f)
            }
            if (ok && !isPdf(f)) { f.delete(); ok = false }
            handler.post {
                if (ok && f.exists()) openDocument() else showError(res)
            }
        }.start()
    }

    /** متابعة تنزيل مدير النظام حتى الاكتمال أو الفشل (حتى دقيقتين) */
    private fun pollSystemDownload(id: Long, f: File): Boolean {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as? android.app.DownloadManager ?: return false
        val start = android.os.SystemClock.elapsedRealtime()
        while (android.os.SystemClock.elapsedRealtime() - start < 120_000) {
            val q = android.app.DownloadManager.Query().setFilterById(id)
            dm.query(q)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val status = cursor.getInt(
                        cursor.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS))
                    if (status == android.app.DownloadManager.STATUS_SUCCESSFUL) return f.exists() && f.length() > 0
                    if (status == android.app.DownloadManager.STATUS_FAILED) return false
                }
            }
            android.os.SystemClock.sleep(700)
        }
        return false
    }

    /** رسالة خطأ داخل شاشة العارض: تعرض السبب الحقيقي، والضغط يعيد المحاولة */
    private fun showError(res: Downloader.FetchResult) {
        val reason = when {
            res.httpCode == 401 || res.httpCode == 403 -> "الخادم رفض الطلب (HTTP ${res.httpCode})"
            res.httpCode == 404 -> "الملف غير موجود على الخادم (HTTP 404)"
            res.err.contains("UnknownHost") -> "تعذّر الوصول إلى خادم المستودع"
            res.err.contains("Connect") || res.err.contains("timeout", true) -> "انتهت مهلة الاتصال"
            res.err.contains("SSL") -> "مشكلة في أمان الاتصال"
            res.err.isNotBlank() -> res.err
            else -> "فشل التنزيل"
        }
        tvLoading.visibility = View.VISIBLE
        tvLoading.text = if (fileUrl.isNotBlank())
            getString(R.string.pdf_error_retry, reason)
        else
            getString(R.string.pdf_error_offline)
        tvLoading.setOnClickListener {
            if (fileUrl.isNotBlank()) downloadThenOpen()
        }
        Ui.toast(this, getString(R.string.download_failed))
    }

    private fun openDocument() {
        tvLoading.visibility = View.VISIBLE
        tvLoading.text = getString(R.string.loading_pdf)
        tvLoading.setOnClickListener(null)
        Thread {
            try {
                val f = File(filePath)
                if (!f.exists()) throw IllegalArgumentException("missing file")
                val fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
                val r = PdfRenderer(fd)
                pfd = fd
                renderer = r
                pageCount = r.pageCount
                handler.post {
                    tvLoading.visibility = View.GONE
                    ivPage.visibility = View.VISIBLE
                    renderPage()
                }
            } catch (e: Exception) {
                handler.post {
                    // ملف تالف محلياً؟ أعِد تنزيله مرة واحدة، وإلا افتح بتطبيق خارجي
                    val f = File(filePath)
                    if (!retriedOnce && fileUrl.isNotBlank()) {
                        retriedOnce = true
                        downloadThenOpen()
                    } else {
                        Ui.toast(this, getString(R.string.error_pdf))
                        if (f.exists()) Downloader.openExternal(this, f)
                        finish()
                    }
                }
            }
        }.start()
    }

    private fun goTo(index: Int) {
        if (index < 0 || index >= pageCount) return
        pageIndex = index
        renderPage()
    }

    private fun setZoom(z: Float) {
        zoom = z.coerceIn(1.0f, 4.0f)
        renderPage()
    }

    private fun renderPage() {
        val r = renderer ?: return
        if (!rendering.compareAndSet(false, true)) return
        tvLoading.visibility = View.VISIBLE
        Thread {
            try {
                val page = r.openPage(pageIndex)
                val metrics = resources.displayMetrics
                val targetW = ((metrics.widthPixels - dp(16)) * zoom).toInt().coerceAtMost(2400)
                val scale = targetW.toFloat() / page.width
                val w = targetW
                val h = (page.height * scale).toInt().coerceAtMost(4200)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(0xFFFFFFFF.toInt())
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                handler.post {
                    ivPage.setImageBitmap(bmp)
                    tvIndicator.text = getString(R.string.page_indicator, pageIndex + 1, pageCount)
                    tvLoading.visibility = View.GONE
                    rendering.set(false)
                }
            } catch (e: Exception) {
                handler.post {
                    tvLoading.visibility = View.GONE
                    rendering.set(false)
                    Ui.toast(this, getString(R.string.error_pdf))
                }
            }
        }.start()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    private fun getColorCompat(attr: Int): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }

    override fun onDestroy() {
        super.onDestroy()
        try { renderer?.close() } catch (_: Exception) { }
        try { pfd?.close() } catch (_: Exception) { }
    }
}
