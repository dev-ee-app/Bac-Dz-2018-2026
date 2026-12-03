package dz.bacprep.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * طبقة الوصول للمحتوى:
 * - الافتراضي: ملف assets/content.json (يعمل دون اتصال)
 * - التحديث: رابط JSON خارجي يُحفظ محلياً ويُستخدم من بعدها (وضع أونلاين)
 */
object Repository {

    @Volatile
    var content: Content? = null
        private set

    private const val REMOTE_FILE = "content_remote.json"

    fun init(ctx: Context) {
        val embedded = try { parseDefault(ctx) } catch (_: Exception) { null }
        val f = File(ctx.filesDir, REMOTE_FILE)
        var remote: Content? = null
        if (f.exists()) {
            try { remote = parse(f.readText(Charsets.UTF_8)) } catch (_: Exception) { remote = null }
            // نسخة مخزنة معطوبة (روابط قديمة مكسورة)؟ احذفها واستخدم المضمّن
            if (remote != null && !isSane(remote)) { f.delete(); remote = null }
            // نسخة مخزنة أقدم من نسخة التطبيق المضمّنة؟ احذفها واستخدم المضمّن
            if (remote != null && remote.contentVersion < (embedded?.contentVersion ?: 0)) {
                f.delete(); remote = null
            }
        }
        content = remote ?: embedded ?: parseDefault(ctx)
    }

    /** فحص سلامة المحتوى: بنية صحيحة وروابط خالية من النمط المعطوب المعروف */
    private fun isSane(c: Content): Boolean {
        if (c.streams.isEmpty() || c.exams.isEmpty()) return false
        val withUrl = c.exams.filter { it.pdfUrl.isNotBlank() }
        if (withUrl.isEmpty()) return true
        val bad = withUrl.count { it.pdfUrl.contains("/main/main/") ||
            it.pdfUrl.contains("raw.githubusercontent.com") && !it.pdfUrl.contains("%") && it.pdfUrl.contains(" ") }
        return bad * 10 < withUrl.size
    }

    private fun parseDefault(ctx: Context): Content {
        val text = ctx.assets.open("content.json").bufferedReader().use { it.readText() }
        return parse(text)
    }

    /** تفعيل محتوى جديد قادم من رابط خارجي (مع تحقق من صحة البنية والروابط) */
    @Synchronized
    fun applyRemote(ctx: Context, text: String): Boolean {
        return try {
            val c = parse(text)
            if (!isSane(c)) return false
            File(ctx.filesDir, REMOTE_FILE).writeText(text, Charsets.UTF_8)
            content = c
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resetToDefault(ctx: Context) {
        File(ctx.filesDir, REMOTE_FILE).delete()
        content = parseDefault(ctx)
    }

    fun parse(text: String): Content {
        val root = JSONObject(text)
        val streams = mutableListOf<Stream>()
        val arrS = root.optJSONArray("streams") ?: JSONArray()
        for (i in 0 until arrS.length()) {
            val o = arrS.getJSONObject(i)
            streams.add(Stream(
                o.getString("id"),
                o.getString("name"),
                o.optString("emoji", ""),
                o.optString("color", "#1E5AF0"),
                o.optString("icon", "")
            ))
        }
        val subjects = mutableListOf<Subject>()
        val arrJ = root.optJSONArray("subjects") ?: JSONArray()
        for (i in 0 until arrJ.length()) {
            val o = arrJ.getJSONObject(i)
            subjects.add(Subject(
                o.getString("id"),
                o.getString("streamId"),
                o.getString("name"),
                o.optString("emoji", ""),
                o.optString("icon", "")
            ))
        }
        val exams = mutableListOf<Exam>()
        val arrE = root.optJSONArray("exams") ?: JSONArray()
        for (i in 0 until arrE.length()) {
            val o = arrE.getJSONObject(i)
            exams.add(Exam(
                o.getString("id"),
                o.getInt("year"),
                o.optString("session", "عادية"),
                o.getString("streamId"),
                o.getString("subjectId"),
                o.optString("pdfUrl", ""),
                o.optString("solutionUrl", "")
            ))
        }
        val meta = root.optJSONObject("app")
        return Content(root.optString("updated", ""),
            meta?.optInt("contentVersion", 0) ?: 0, streams, subjects, exams)
    }

    // ---------- أدوات استعلام ----------

    fun streamById(id: String): Stream? = content?.streams?.firstOrNull { it.id == id }

    fun streamName(id: String): String = streamById(id)?.name ?: ""

    fun subjectsOf(streamId: String): List<Subject> =
        content?.subjects?.filter { it.streamId == streamId } ?: emptyList()

    fun subject(streamId: String, subjectId: String): Subject? =
        content?.subjects?.firstOrNull { it.streamId == streamId && it.id == subjectId }

    fun subjectName(streamId: String, subjectId: String): String =
        subject(streamId, subjectId)?.name ?: subjectId

    fun subjectEmoji(streamId: String, subjectId: String): String =
        subject(streamId, subjectId)?.emoji ?: ""

    /** اسم أيقونة المادة (Material Icons) */
    fun subjectIcon(streamId: String, subjectId: String): String =
        subject(streamId, subjectId)?.icon ?: ""

    fun examsOf(streamId: String, subjectId: String?, session: String?): List<Exam> {
        val c = content ?: return emptyList()
        return c.exams.filter { ex ->
            ex.streamId == streamId &&
            (subjectId == null || ex.subjectId == subjectId) &&
            (session == null || ex.session == session)
        }.sortedWith(compareByDescending<Exam> { it.year }.thenBy { it.subjectId })
    }

    fun yearsOf(streamId: String): List<Int> =
        (content?.exams?.filter { it.streamId == streamId }?.map { it.year } ?: emptyList())
            .distinct().sortedDescending()

    fun examById(id: String): Exam? = content?.exams?.firstOrNull { it.id == id }

    fun favoriteExams(): List<Exam> {
        val c = content ?: return emptyList()
        return c.exams.filter { Prefs.isFav(it.id) }
            .sortedWith(compareByDescending<Exam> { it.year })
    }

    fun search(query: String): List<Exam> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val c = content ?: return emptyList()
        return c.exams.filter { ex ->
            subjectName(ex.streamId, ex.subjectId).contains(q) ||
            streamName(ex.streamId).contains(q) ||
            ex.year.toString().contains(q) ||
            ex.session.contains(q)
        }.sortedWith(compareByDescending<Exam> { it.year })
    }
}
