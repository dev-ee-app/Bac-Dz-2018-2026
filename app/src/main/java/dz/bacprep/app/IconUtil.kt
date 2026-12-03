package dz.bacprep.app

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView

/**
 * أيقونات Material Icons الرسمية (خط متجه بدل الإيموجي).
 * الخط: assets/fonts/MaterialIcons-Regular.ttf
 */
object IconUtil {

    private var tf: Typeface? = null

    fun typeface(ctx: Context): Typeface {
        val cached = tf
        if (cached != null) return cached
        val t = Typeface.createFromAsset(ctx.assets, "fonts/MaterialIcons-Regular.ttf")
        tf = t
        return t
    }

    /** إرجاع محرف الأيقونة بالاسم؛ مع بديل افتراضي إن لم يوجد الاسم */
    fun glyph(name: String): String {
        val cp = CODEPOINTS[name] ?: CODEPOINTS["school"] ?: return ""
        return String(Character.toChars(cp))
    }

    /** ضبط أيقونة على TextView: الخط + المحرف */
    fun apply(tv: TextView, name: String) {
        if (name.isBlank()) return
        tv.typeface = typeface(tv.context)
        tv.text = glyph(name)
    }

    // نقاط الترميز من الملف الرسمي MaterialIcons-Regular.codepoints
    private val CODEPOINTS: Map<String, Int> = mapOf(
        "science" to 0xea4b,
        "calculate" to 0xea5f,
        "engineering" to 0xea3d,
        "business_center" to 0xeb3f,
        "menu_book" to 0xea19,
        "language" to 0xe894,
        "biotech" to 0xea3a,
        "precision_manufacturing" to 0xf049,
        "construction" to 0xea3c,
        "electrical_services" to 0xf102,
        "settings" to 0xe8b8,
        "translate" to 0xe8e2,
        "mosque" to 0xeab2,
        "map" to 0xe55b,
        "trending_up" to 0xe8e5,
        "account_balance" to 0xe84f,
        "bolt" to 0xea0b,
        "psychology" to 0xea4a,
        "gavel" to 0xe90e,
        "computer" to 0xe30a,
        "school" to 0xe80c,
        "description" to 0xe873,
        "fact_check" to 0xf0c5,
        "star" to 0xe838,
        "search" to 0xe8b6,
        "download" to 0xf090,
        "refresh" to 0xe5d5,
        "cloud_sync" to 0xeb5a,
        "quiz" to 0xf04c,
        "history_edu" to 0xea3e,
        "functions" to 0xe24d,
        "architecture" to 0xea3b,
        "public" to 0xe80b,
        "auto_stories" to 0xea66,
        "law" to 0xea30,
        "leaderboard" to 0xe95c,
        "insights" to 0xf092,
        "task_alt" to 0xe2e6,
        "schedule" to 0xe8b5,
        "folder" to 0xe2c8,
        "cloud_done" to 0xe2c3,
        "cloud_off" to 0xeb53
    )
}
