package dz.bacprep.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.GZIPInputStream

/**
 * مزامنة موضوعات البكالوريا من مستودع GitHub يحتوي ملفات PDF.
 *
 * المستودع الافتراضي: dev-ee-app/bac-dz (بنية pdfs/{سنة}/{شعبة ...}/{ملف_subject|_correction.pdf})
 *
 * قنوات الجلب بالترتيب:
 *  1) GitHub Trees API (يعمل للمستودعات الخاصة مع رمز وصول PAT)
 *  2) jsDelivr API (للعامة، بلا حدود معدل)
 *  3) codeload tar.gz (للعامة، بديل أخير)
 *
 * التصنيف يطابق منطق المولّد: توحيد الهمزات والمسافات، مطابقة المادة بأسماء
 * معروفة، الشعبة من المجلد، السنة من "بكالوريا YYYY" أو مجلد السنة،
 * الحل من اللاحقة _correction أو كلمات التصحيح.
 */
object GitHubSync {

    const val DEFAULT_REPO = "dev-ee-app/bac-dz"
    private const val DEFAULT_BRANCH = "main"

    data class Result(val ok: Boolean, val message: String)

    data class RepoRef(val owner: String, val repo: String, val branch: String)

    // ---------- تحليل إدخال المستخدم ----------

    fun parseRepoInput(input: String, defaultBranch: String): RepoRef? {
        var s = input.trim().removeSuffix("/")
        if (s.isEmpty()) return null
        var branch = defaultBranch.trim().ifEmpty { DEFAULT_BRANCH }
        val at = s.lastIndexOf('@')
        if (at > 0 && s.substring(at + 1).matches(Regex("[A-Za-z0-9._/-]+"))) {
            branch = s.substring(at + 1)
            s = s.substring(0, at)
        }
        s = s.removeSuffix(".git")
        val m = Regex("github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/?$").find(s)
        val owner: String
        val repo: String
        if (m != null) {
            owner = m.groupValues[1]; repo = m.groupValues[2]
        } else {
            val parts = s.split('/')
            if (parts.size < 2) return null
            owner = parts[parts.size - 2].trim()
            repo = parts[parts.size - 1].trim()
        }
        if (owner.isEmpty() || repo.isEmpty()) return null
        return RepoRef(owner, repo, branch)
    }

    // ---------- التطبيع والمطابقة ----------

    data class Parsed(val streamId: String, val subjectKey: String, val subjectName: String,
                      val subjectIcon: String, val year: Int, val session: String,
                      val isSolution: Boolean)

    /** توحيد للمقارنة: فواصل -> مسافة، همزات -> ا، ثم حذف كل المسافات */
    private fun norm(s: String): String {
        var t = s.lowercase().replace('_', ' ').replace('-', ' ').replace('.', ' ')
        t = Regex("\\s+").replace(t, " ").trim()
        for (h in "أإآ") t = t.replace(h, 'ا')
        return t.replace(" ", "")
    }

    data class SubjDef(val label: String, val key: String, val name: String, val icon: String)

    private val SUBJECTS = listOf(
        SubjDef("علوم الطبيعة والحياة", "svt", "علوم الطبيعة والحياة", "biotech"),
        SubjDef("العلوم الطبيعية", "svt", "علوم الطبيعة والحياة", "biotech"),
        SubjDef("هندسة الطرائق", "tech_proc", "هندسة الطرائق", "precision_manufacturing"),
        SubjDef("الهندسة المدنية", "tech_civil", "الهندسة المدنية", "construction"),
        SubjDef("الهندسة الكهربائية", "tech_elec", "الهندسة الكهربائية", "electrical_services"),
        SubjDef("الهندسة الميكانيكية", "tech_mech", "الهندسة الميكانيكية", "settings"),
        SubjDef("التكنولوجيا", "tech", "التكنولوجيا", "engineering"),
        SubjDef("اللغة الأمازيغية", "amazigh", "اللغة الأمازيغية", "translate"),
        SubjDef("العلوم الإسلامية", "islam", "العلوم الإسلامية", "mosque"),
        SubjDef("التاريخ والجغرافيا", "hist", "التاريخ والجغرافيا", "map"),
        SubjDef("اللغة العربية", "arab", "اللغة العربية", "menu_book"),
        SubjDef("اللغة الفرنسية", "fr", "اللغة الفرنسية", "language"),
        SubjDef("اللغة الإنجليزية", "en", "اللغة الإنجليزية", "language"),
        SubjDef("اللغة الألمانية", "de", "اللغة الألمانية", "language"),
        SubjDef("اللغة الإسبانية", "es", "اللغة الإسبانية", "language"),
        SubjDef("اللغة الإيطالية", "it", "اللغة الإيطالية", "language"),
        SubjDef("الاقتصاد والمناجمنت", "eco", "الاقتصاد والمناجمنت", "trending_up"),
        SubjDef("التسيير المحاسبي", "compta", "التسيير المحاسبي والمالي", "account_balance"),
        SubjDef("الفيزياء", "phys", "الفيزياء", "bolt"),
        SubjDef("الفلسفة", "philo", "الفلسفة", "psychology"),
        SubjDef("الرياضيات", "math", "الرياضيات", "calculate"),
        SubjDef("القانون", "law", "القانون", "gavel"),
        SubjDef("المعلوماتية", "info", "المعلوماتية", "computer"),
        SubjDef("الإعلام الآلي", "info", "الإعلام الآلي", "computer"),
        // مفاتيح إنجليزية/فرنسية عامة (لمستودعات أخرى)
        SubjDef("svt", "svt", "علوم الطبيعة والحياة", "biotech"),
        SubjDef("physique", "phys", "الفيزياء", "bolt"),
        SubjDef("chimie", "phys", "الفيزياء", "bolt"),
        SubjDef("math", "math", "الرياضيات", "calculate"),
        SubjDef("philo", "philo", "الفلسفة", "psychology"),
        SubjDef("anglais", "en", "اللغة الإنجليزية", "language"),
        SubjDef("francais", "fr", "اللغة الفرنسية", "language"),
        SubjDef("arabe", "arab", "اللغة العربية", "menu_book"),
        SubjDef("histoire", "hist", "التاريخ والجغرافيا", "map"),
        SubjDef("islamique", "islam", "العلوم الإسلامية", "mosque"),
        SubjDef("informatique", "info", "المعلوماتية", "computer"),
        SubjDef("amazigh", "amazigh", "اللغة الأمازيغية", "translate")
    )

    data class StreamDef(val label: String, val key: String, val name: String,
                         val color: String, val icon: String)

    private val STREAMS = listOf(
        StreamDef("علوم تجريبية", "sc_exp", "علوم تجريبية", "#0E9F6E", "science"),
        StreamDef("رياضيات", "math", "رياضيات", "#1E5AF0", "calculate"),
        StreamDef("تقني رياضي", "tech_math", "تقني رياضي", "#7C3AED", "engineering"),
        StreamDef("تسيير واقتصاد", "gestion", "تسيير واقتصاد", "#D97706", "business_center"),
        StreamDef("آداب وفلسفة", "lettres", "آداب وفلسفة", "#DC2626", "menu_book"),
        StreamDef("لغات أجنبية", "langues", "لغات أجنبية", "#0891B2", "language")
    )

    private val SOLUTION_WORDS = listOf("correction", "corrige", "solution", "تصحيح", "حل")
    private val CATCHUP_WORDS = listOf("remplacement", "special", "catchup",
        "استدراكية", "استثنائية", "بجاية", "البليدة")

    /** استخراج السنة بنافذة منزلقة (يتجنب مشكلة المطابقات غير المتداخلة في Regex) */
    private fun detectYear(text: String): Int? {
        val candidates = mutableListOf<Int>()
        var i = 0
        while (i + 4 <= text.length) {
            val w = text.substring(i, i + 4)
            if (w.all { it.isDigit() }) {
                w.toIntOrNull()?.let { if (it in 1990..2035) candidates.add(it) }
            }
            i++
        }
        return candidates.maxOrNull()
    }

    /** تصنيف مسار ملف داخل المستودع */
    fun classify(path: String): Parsed? {
        val nameLower = path.substringAfterLast('/')
        if (!nameLower.lowercase().endsWith(".pdf")) return null

        val n = norm(path)
        val year = detectYear(nameLower) ?: detectYear(path) ?: return null
        val isSolution = SOLUTION_WORDS.any { norm(it) in n }
        val session = if (CATCHUP_WORDS.any { norm(it) in n }) "استدراكية" else "عادية"

        // المادة: مطابقة بأسماء معروفة على المسار كاملاً
        var subjectKey = ""
        var subjectName = ""
        var subjectIcon = ""
        for (sd in SUBJECTS) {
            if (norm(sd.label) in n) {
                subjectKey = sd.key; subjectName = sd.name; subjectIcon = sd.icon; break
            }
        }
        if (subjectKey.isEmpty()) { subjectKey = "other"; subjectName = "مواد أخرى"; subjectIcon = "description" }

        // الشعبة: من مجلدات المسار أولاً (الأدق في بنية pdfs/{سنة}/{شعبة})
        var streamId = ""
        var streamName = ""
        var streamColor = "#1E5AF0"
        var streamIcon = "school"
        val folders = path.split('/').dropLast(1)
        for ((label, key, nm, color, icon) in STREAMS) {
            if (folders.any { norm(it).contains(norm(label)) }) {
                streamId = key; streamName = nm; streamColor = color; streamIcon = icon; break
            }
        }
        if (streamId.isEmpty()) {
            // بديل: من اسم الملف نفسه، ثم افتراضيات حسب المادة
            val st = STREAMS.firstOrNull { norm(it.label) in n }
            if (st != null) {
                streamId = st.key; streamName = st.name; streamColor = st.color; streamIcon = st.icon
            } else {
                streamId = when (subjectKey) {
                    "math" -> "math"
                    "tech", "tech_proc", "tech_civil", "tech_elec", "tech_mech", "info" -> "tech_math"
                    "eco", "compta", "law" -> "gestion"
                    "philo", "arab" -> "lettres"
                    else -> "sc_exp"
                }
                val sd = STREAMS.first { it.key == streamId }
                streamName = sd.name; streamColor = sd.color; streamIcon = sd.icon
            }
        }

        return Parsed(streamId, subjectKey, subjectName, subjectIcon, year, session, isSolution)
    }

    // ---------- قنوات جلب قائمة المسارات ----------

    private fun httpGet(url: String, token: String, accept: String): Pair<Int, String?> {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", accept)
        if (token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
        val code = conn.responseCode
        if (code != 200) {
            conn.errorStream?.close()
            return Pair(code, null)
        }
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        return Pair(code, text)
    }

    /** القناة 1: GitHub Trees API */
    private fun viaApi(ref: RepoRef, token: String): Pair<String?, List<String>> {
        val url = "https://api.github.com/repos/${ref.owner}/${ref.repo}/git/trees/${ref.branch}?recursive=1"
        val (code, text) = httpGet(url, token, "application/vnd.github+json")
        if (code != 200 || text == null) {
            val msg = when (code) {
                401, 403 -> "تم رفض الوصول إلى GitHub API (${code})"
                404 -> "المستودع أو الفرع غير موجود عبر API (404)"
                else -> "GitHub API غير متاح (${code})"
            }
            return Pair(msg, emptyList())
        }
        val root = JSONObject(text)
        val arr = root.optJSONArray("tree") ?: return Pair("استجابة غير صالحة", emptyList())
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val node = arr.getJSONObject(i)
            if (node.optString("type") == "blob") out.add(node.optString("path"))
        }
        val note = if (root.optBoolean("truncated", false))
            " (تنبيه: المستودع ضخم وقُصّ جزء من القائمة)" else null
        return Pair(note, out)
    }

    /** القناة 2: jsDelivr API (بلا حدود معدل — للمستودعات العامة) */
    private fun viaJsDelivr(ref: RepoRef): Pair<String?, List<String>> {
        val url = "https://data.jsdelivr.com/v1/packages/gh/${ref.owner}/${ref.repo}@${ref.branch}"
        val (code, text) = httpGet(url, "", "application/json")
        if (code != 200 || text == null) return Pair("jsDelivr غير متاح (${code})", emptyList())
        val root = JSONObject(text)
        val files = root.optJSONArray("files") ?: return Pair("استجابة jsDelivr غير صالحة", emptyList())
        val out = mutableListOf<String>()
        fun walk(node: JSONObject, prefix: String) {
            val type = node.optString("type")
            val name = node.optString("name")
            if (type == "file") { out.add(prefix + name); return }
            val children = node.optJSONArray("files") ?: return
            for (i in 0 until children.length()) walk(children.getJSONObject(i), prefix + name + "/")
        }
        for (i in 0 until files.length()) walk(files.getJSONObject(i), "")
        return Pair(null, out)
    }

    /** القناة 3: تنزيل tarball وقراءة أسماء الملفات منه */
    fun viaTarball(ref: RepoRef): Pair<String?, List<String>> {
        val url = "https://codeload.github.com/${ref.owner}/${ref.repo}/tar.gz/refs/heads/${ref.branch}"
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        val code = conn.responseCode
        if (code != 200) return Pair("codeload غير متاح (${code})", emptyList())
        // حماية: لا تنزيل أرشيف ضخم (مستودع > 150MB يعني ملايين الملفات)
        val len = conn.contentLengthLong
        if (len > 150_000_000L) {
            conn.errorStream?.close()
            return Pair("المستودع كبير جداً للقناة (${len / 1048576}MB)", emptyList())
        }
        val out = mutableListOf<String>()
        try {
            val gz = GZIPInputStream(conn.inputStream, 65536)
            val head = ByteArray(512)
            val scratch = ByteArray(8192)
            while (true) {
                var off = 0
                while (off < 512) {
                    val r = gz.read(head, off, 512 - off)
                    if (r < 0) return Pair(null, out)
                    off += r
                }
                if (head[0].toInt() == 0) return Pair(null, out) // نهاية الأرشيف
                var name = String(head, 0, 100, Charsets.UTF_8).trim(' ', '\u0000')
                val prefix = String(head, 345, 155, Charsets.UTF_8).trim(' ', '\u0000')
                if (prefix.isNotEmpty()) name = "$prefix/$name"
                val sizeStr = String(head, 124, 12, Charsets.US_ASCII).trim(' ', '\u0000')
                var size = 0L
                if (sizeStr.isNotEmpty()) size = java.lang.Long.parseLong(sizeStr, 8)
                // تجاوز محتوى الملف حتى حد الـ 512
                var remain = ((size + 511) / 512) * 512
                while (remain > 0) {
                    val got = gz.read(scratch, 0, minOf(remain, scratch.size.toLong()).toInt())
                    if (got < 0) break
                    remain -= got
                }
                out.add(name)
                if (out.size > 100000) break // حماية
            }
        } catch (e: Exception) {
            if (out.isEmpty()) return Pair("تعذّر قراءة الأرشيف: ${e.message ?: ""}", emptyList())
        }
        return Pair(null, out)
    }

    /**
     * يجلب قائمة مسارات المستودع عبر القنوات الثلاث بالترتيب.
     */
    private fun fetchPaths(ref: RepoRef, token: String): Triple<String?, List<String>, String> {
        val (apiNote, apiPaths) = viaApi(ref, token)
        if (apiPaths.isNotEmpty()) return Triple(apiNote, apiPaths, "GitHub API")

        val (jsErr, jsPaths) = viaJsDelivr(ref)
        if (jsPaths.isNotEmpty()) return Triple(null, jsPaths, "jsDelivr")

        val (tarErr, tarPaths) = viaTarball(ref)
        if (tarPaths.isNotEmpty()) return Triple(null, tarPaths, "tarball")

        return Triple("${apiNote ?: ""} • $jsErr • $tarErr", emptyList(), "")
    }

    // ---------- المزامنة الرئيسية ----------

    fun sync(ctx: Context, input: String, branchInput: String, token: String): Result {
        val ref = parseRepoInput(input, branchInput)
            ?: return Result(false, "صيغة المستودع غير صحيحة — مثال: owner/repo")
        Prefs.setGhRepo("${ref.owner}/${ref.repo}")
        Prefs.setGhBranch(ref.branch)
        if (token.isNotBlank()) Prefs.setGhToken(token.trim())
        val usedToken = token.trim()

        val (errNote, paths, channel) = fetchPaths(ref, usedToken)
        if (paths.isEmpty()) {
            return Result(false, "تعذّر الوصول للمستودع: ${errNote ?: "غير معروف"}\n"
                + "تحقق من الرابط، وإن كان المستودع خاصاً أدخل رمز وصول PAT صالحاً")
        }

        val pdfPaths = paths.filter { it.substringAfterLast('/').lowercase().endsWith(".pdf") }
        if (pdfPaths.isEmpty()) return Result(false, "لم أجد أي ملف PDF في المستودع")

        data class Item(val parsed: Parsed, val rawUrl: String)
        val items = mutableListOf<Item>()
        for (path in pdfPaths) {
            val parsed = classify(path) ?: continue
            val raw = "https://raw.githubusercontent.com/${ref.owner}/${ref.repo}/${ref.branch}/" +
                path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8") }
            items.add(Item(parsed, raw))
        }
        if (items.isEmpty()) return Result(false, "ملفات PDF موجودة لكن تعذّر تصنيفها")

        data class ExamKey(val stream: String, val subj: String, val year: Int, val session: String)
        val examMap = LinkedHashMap<ExamKey, Pair<String?, String?>>() // (موضوع, حل)
        val subjectDefs = LinkedHashMap<Pair<String, String>, SubjDef>()
        for (it in items) {
            val sKey = Pair(it.parsed.streamId, it.parsed.subjectKey)
            subjectDefs.putIfAbsent(sKey, SubjDef(it.parsed.subjectName, it.parsed.subjectKey,
                it.parsed.subjectName, it.parsed.subjectIcon))
            val k = ExamKey(it.parsed.streamId, it.parsed.subjectKey, it.parsed.year, it.parsed.session)
            val cur = examMap.getOrDefault(k, Pair(null, null))
            examMap[k] = if (it.parsed.isSolution) Pair(cur.first, it.rawUrl) else Pair(it.rawUrl, cur.second)
        }

        val out = JSONObject()
        val meta = JSONObject()
        meta.put("name", "بكالوريا الجزائر")
        meta.put("contentVersion", 4)
        meta.put("updated", java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()))
        meta.put("source", "github:${ref.owner}/${ref.repo}@${ref.branch}")
        out.put("app", meta)

        val usedStreams = items.map { it.parsed.streamId }.toSet()
        val arrStreams = JSONArray()
        for ((_, key, name, color, icon) in STREAMS) {
            if (key in usedStreams) {
                val s = JSONObject()
                s.put("id", key); s.put("name", name)
                s.put("emoji", ""); s.put("icon", icon); s.put("color", color)
                arrStreams.put(s)
            }
        }
        out.put("streams", arrStreams)

        val arrSubjects = JSONArray()
        for ((key, sd) in subjectDefs) {
            val s = JSONObject()
            s.put("id", key.second); s.put("streamId", key.first)
            s.put("name", sd.name); s.put("emoji", ""); s.put("icon", sd.icon)
            arrSubjects.put(s)
        }
        out.put("subjects", arrSubjects)

        val arrExams = JSONArray()
        for ((k, urls) in examMap) {
            val e = JSONObject()
            e.put("id", "${k.stream}-${k.subj}-${k.year}-${if (k.session == "عادية") "main" else "catchup"}")
            e.put("year", k.year)
            e.put("session", k.session)
            e.put("streamId", k.stream)
            e.put("subjectId", k.subj)
            e.put("pdfUrl", urls.first ?: "")
            e.put("solutionUrl", urls.second ?: "")
            arrExams.put(e)
        }
        out.put("exams", arrExams)

        if (!Repository.applyRemote(ctx, out.toString()))
            return Result(false, "فشل بناء المحتوى من المستودع")

        val extras = (errNote ?: "") + " • القناة: $channel"
        return Result(true, "تم استيراد ${examMap.size} موضوع من ${items.size} ملف PDF$extras")
    }
}
