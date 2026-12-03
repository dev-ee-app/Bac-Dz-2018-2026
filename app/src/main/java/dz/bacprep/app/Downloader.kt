package dz.bacprep.app

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.net.URLDecoder
import java.text.DecimalFormat
import java.util.Locale

/**
 * إدارة ملفات PDF: التنزيل (أونلاين)، التخزين المحلي (أوفلاين)، الفتح والمشاركة.
 * الملفات تُحفظ في مجلد خاص بالتطبيق (بدون أي صلاحيات تخزين).
 */
object Downloader {

    const val DIR = "exams"
    const val AUTHORITY = "dz.bacprep.app.pdf"

    fun fileName(exam: Exam, solution: Boolean): String =
        exam.id + if (solution) "_solution.pdf" else "_exam.pdf"

    fun examsDir(ctx: Context): File {
        val d = ctx.getExternalFilesDir(DIR) ?: File(ctx.filesDir, DIR)
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun examFile(ctx: Context, exam: Exam, solution: Boolean): File =
        File(examsDir(ctx), fileName(exam, solution))

    fun isDownloaded(ctx: Context, exam: Exam, solution: Boolean): Boolean =
        examFile(ctx, exam, solution).exists()

    // ——— الملفات المضمّنة داخل التطبيق (assets/pdfs) — تعمل دون إنترنت نهائياً ———

    private var bundledCache: HashSet<String>? = null

    /** أسماء الملفات المضمّنة داخل APK (تُحمّل مرة واحدة وتُخزَّن) */
    fun bundledNames(ctx: Context): HashSet<String> {
        bundledCache?.let { return it }
        val set = HashSet<String>()
        try { ctx.assets.list("pdfs")?.forEach { set.add(it) } } catch (_: Exception) { }
        bundledCache = set
        return set
    }

    fun isBundled(ctx: Context, exam: Exam, solution: Boolean): Boolean =
        bundledNames(ctx).contains(fileName(exam, solution))

    /** نسخ ملف مضمّن من assets إلى مجلد الامتحانات المحلي (بلا إنترنت) */
    fun copyFromAssets(ctx: Context, exam: Exam, solution: Boolean): Boolean =
        copyFromAssets(ctx, fileName(exam, solution), examFile(ctx, exam, solution))

    fun copyFromAssets(ctx: Context, name: String, outFile: File): Boolean {
        if (!bundledNames(ctx).contains(name)) return false
        if (outFile.exists() && outFile.length() > 0) return true
        val tmp = File(outFile.parentFile, name + ".tmp")
        return try {
            ctx.assets.open("pdfs/$name").use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            }
            if (!tmp.renameTo(outFile)) {
                tmp.copyTo(outFile, overwrite = true)
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            tmp.delete()
            false
        }
    }

    /** تنزيل ملف عبر DownloadManager — يعمل أونلاين ويخزّن نسخة أوفلاين */
    fun enqueue(ctx: Context, exam: Exam, solution: Boolean, url: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val req = DownloadManager.Request(Uri.parse(url))
            req.setTitle(if (solution) "حل — ${Repository.subjectName(exam.streamId, exam.subjectId)} ${exam.year}"
                         else "موضوع — ${Repository.subjectName(exam.streamId, exam.subjectId)} ${exam.year}")
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            req.setDestinationInExternalFilesDir(ctx, DIR, fileName(exam, solution))
            req.setAllowedOverMetered(true)
            req.setAllowedOverRoaming(true)
            // لا نرسل رمز وصول في طلبات التنزيل: المستودع عام، ورمز غير صالح
            // يجعل GitHub يرد 404 بدل 200 (الرمز مطلوب فقط لمكالمات API المزامنة)
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** فتح ملف داخل عارض التطبيق (العارض ينزّل الملف ذاتياً إن لم يكن محمّلاً) */
    fun openInApp(activity: Activity, file: File, title: String, url: String = "") {
        val i = Intent(activity, PdfViewerActivity::class.java)
        i.putExtra("path", file.absolutePath)
        i.putExtra("title", title)
        if (url.isNotBlank()) i.putExtra("url", url)
        activity.startActivity(i)
    }

    /**
     * تنزيل مباشر داخل التطبيق (HttpURLConnection) — يُستخدم لفتح الملف فوراً
     * في العارض المدمج بدل الاعتماد على مدير النظام. ينزّل إلى ملف مؤقت ثم
     * يعيد تسميته عند الاكتمال حتى لا يُفتح ملف ناقص.
     * دائماً بلا رمز وصول: المستودع عام، وGitHub يرد بـ404 (لا 401) عند
     * رمز غير صالح على raw.githubusercontent.com — الرمز مطلوب فقط لمكالمات
     * API في المزامنة وليس لتنزيل الملفات.
     */
    fun fetchDirect(url: String, outFile: File, onProgress: (Int) -> Unit = {}): FetchResult =
        fetchAttempt(url, outFile, onProgress, withToken = false)

    data class FetchResult(val ok: Boolean, val httpCode: Int = 0, val err: String = "")

    private fun fetchAttempt(
        url: String, outFile: File, onProgress: (Int) -> Unit, withToken: Boolean
    ): FetchResult {
        var conn: java.net.HttpURLConnection? = null
        val tmp = File(outFile.parentFile, outFile.name + ".tmp")
        try {
            conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 45000
            conn.instanceFollowRedirects = true
            if (withToken)
                conn.setRequestProperty("Authorization", "Bearer ${Prefs.ghToken()}")
            val code = conn.responseCode
            if (code != 200) return FetchResult(false, code, "HTTP $code")
            val total = conn.contentLength
            var read = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(16384)
                    while (true) {
                        val r = input.read(buf)
                        if (r < 0) break
                        out.write(buf, 0, r)
                        read += r
                        if (total > 0) {
                            val pct = (read * 100 / total).toInt()
                            if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                        }
                    }
                }
            }
            if (total > 0 && tmp.length() < total) { tmp.delete(); return FetchResult(false, code, "incomplete") }
            if (!tmp.renameTo(outFile)) {
                tmp.copyTo(outFile, overwrite = true)
                tmp.delete()
            }
            return FetchResult(true, code)
        } catch (e: Exception) {
            tmp.delete()
            return FetchResult(false, 0, e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    /** تنزيل عبر مدير النظام إلى ملف محدد — مسار بديل داخل العارض، يعيد المعرّف أو null */
    fun enqueueUrl(ctx: Context, url: String, title: String, outFile: File): Long? {
        return try {
            val req = DownloadManager.Request(Uri.parse(url))
            req.setTitle(title)
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_HIDDEN)
            req.setDestinationUri(Uri.fromFile(outFile))
            req.setAllowedOverMetered(true)
            req.setAllowedOverRoaming(true)
            // بلا رمز وصول: المستودع عام، ورمز غير صالح يجعل GitHub يرد 404
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
        } catch (_: Exception) {
            null
        }
    }

    /** فتح ملف بتطبيق خارجي (عبر PdfProvider الداخلي) */
    fun openExternal(ctx: Context, file: File) {
        try {
            val encoded = Uri.encode(file.absolutePath, "")
            val uri = Uri.parse("content://$AUTHORITY/pdf/$encoded")
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(uri, "application/pdf")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(i, "فتح الملف بـ"))
        } catch (_: Exception) {
            if (ctx is Activity) Ui.toast(ctx, "لا يوجد تطبيق يقرأ PDF")
        }
    }

    fun share(ctx: Context, file: File, text: String) {
        try {
            val encoded = Uri.encode(file.absolutePath, "")
            val uri = Uri.parse("content://$AUTHORITY/pdf/$encoded")
            val i = Intent(Intent.ACTION_SEND)
            i.type = "application/pdf"
            i.putExtra(Intent.EXTRA_STREAM, uri)
            i.putExtra(Intent.EXTRA_TEXT, text)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(i, "مشاركة"))
        } catch (_: Exception) { }
    }

    fun sizeLabel(f: File): String {
        val len = f.length().toDouble()
        if (len < 1024) return "${len.toLong()} B"
        val kb = len / 1024.0
        if (kb < 1024) return "${DecimalFormat("#.#").format(kb)} KB"
        return "${DecimalFormat("#.#").format(kb / 1024.0)} MB"
    }
}
