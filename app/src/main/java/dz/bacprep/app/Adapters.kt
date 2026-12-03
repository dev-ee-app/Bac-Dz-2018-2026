package dz.bacprep.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import java.io.File

/**
 * محوّلات (Adapters) عامة بدون مكتبات خارجية.
 */

// ---------- بطاقات الشعب في الرئيسية ----------
class StreamAdapter(private val ctx: Context) : BaseAdapter() {
    private val inflater = LayoutInflater.from(ctx)
    private val streams: List<Stream> = Repository.content?.streams ?: emptyList()

    override fun getCount() = streams.size
    override fun getItem(position: Int) = streams[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: inflater.inflate(R.layout.item_stream, parent, false)
        val s = streams[position]
        val emoji = v.findViewById<TextView>(R.id.tv_stream_emoji)
        val name = v.findViewById<TextView>(R.id.tv_stream_name)
        val count = v.findViewById<TextView>(R.id.tv_stream_count)
        if (s.icon.isNotBlank()) IconUtil.apply(emoji, s.icon) else emoji.text = s.emoji
        try { emoji.setTextColor(Color.parseColor(s.color)) } catch (_: Exception) { }
        name.text = s.name
        val n = Repository.examsOf(s.id, null, null).size
        count.text = "$n موضوع"
        // بطاقة بلون الشعبة
        try {
            val card = v.findViewById<View>(R.id.card_stream)
            val bg = GradientDrawable()
            bg.cornerRadius = ctx.resources.getDimension(R.dimen.radius_card)
            bg.setColor(Ui.withAlpha(Color.parseColor(s.color), 22))
            card.background = bg
        } catch (_: Exception) { }
        return v
    }
}

// ---------- بطاقات المواد داخل شعبة (شاشة التصفح) ----------
class SubjectAdapter(private val ctx: Context, private val streamId: String) : BaseAdapter() {
    private val inflater = LayoutInflater.from(ctx)
    private val subjects: List<Subject> = Repository.subjectsOf(streamId)

    override fun getCount() = subjects.size
    override fun getItem(position: Int) = subjects[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: inflater.inflate(R.layout.item_subject, parent, false)
        val s = subjects[position]
        val icon = v.findViewById<TextView>(R.id.tv_subject_icon)
        val name = v.findViewById<TextView>(R.id.tv_subject_name)
        val count = v.findViewById<TextView>(R.id.tv_subject_count)
        if (s.icon.isNotBlank()) IconUtil.apply(icon, s.icon) else icon.text = s.emoji
        name.text = s.name
        val n = Repository.examsOf(streamId, s.id, null).size
        count.text = "$n موضوع"
        return v
    }
}

// ---------- بطاقات الأدوات في الرئيسية ----------
data class ToolItem(val label: String, val iconRes: Int)

class ToolAdapter(private val ctx: Context, private val items: List<ToolItem>) : BaseAdapter() {
    private val inflater = LayoutInflater.from(ctx)
    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: inflater.inflate(R.layout.item_tool, parent, false)
        val icon = v.findViewById<ImageView>(R.id.iv_tool_icon)
        val label = v.findViewById<TextView>(R.id.tv_tool_label)
        icon.setImageResource(items[position].iconRes)
        label.text = items[position].label
        return v
    }
}

// ---------- بطاقات الموضوعات (تصفح / بحث / مفضلة) ----------
class ExamAdapter(private val ctx: Context, private val items: List<Exam>) : BaseAdapter() {

    var onItemClick: ((Exam) -> Unit)? = null
    var onFavClick: ((Exam) -> Unit)? = null

    private val inflater = LayoutInflater.from(ctx)

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val holder: VH
        val v: View
        if (convertView == null) {
            v = inflater.inflate(R.layout.item_exam, parent, false)
            holder = VH(v)
            v.tag = holder
        } else {
            v = convertView
            holder = v.tag as VH
        }
        val ex = items[position]
        holder.subject.text = Repository.subjectName(ex.streamId, ex.subjectId)
        holder.meta.text = "${Repository.streamName(ex.streamId)} • بكالوريا ${ex.year} • دورة ${ex.session}"
        holder.badgeDone.visibility = if (Prefs.isDone(ex.id)) View.VISIBLE else View.GONE
        holder.badgeSolution.visibility = if (ex.solutionUrl.isNotBlank()) View.VISIBLE else View.GONE
        holder.offline.visibility =
            if (Downloader.isDownloaded(ctx, ex, false) || Downloader.isDownloaded(ctx, ex, true))
                View.VISIBLE else View.GONE
        holder.fav.setImageResource(if (Prefs.isFav(ex.id)) R.drawable.ic_star else R.drawable.ic_star_outline)
        holder.fav.setOnClickListener {
            Prefs.toggleFav(ex.id)
            notifyDataSetChanged()
            onFavClick?.invoke(ex)
        }
        v.setOnClickListener { onItemClick?.invoke(ex) }
        return v
    }

    class VH(v: View) {
        val subject: TextView = v.findViewById(R.id.tv_exam_subject)
        val meta: TextView = v.findViewById(R.id.tv_exam_meta)
        val badgeDone: TextView = v.findViewById(R.id.badge_done)
        val badgeSolution: TextView = v.findViewById(R.id.badge_solution)
        val offline: ImageView = v.findViewById(R.id.iv_offline)
        val fav: ImageButton = v.findViewById(R.id.btn_fav)
    }
}

// ---------- صفوف المكتبة ----------
data class LibraryEntry(val name: String, val path: String)

class LibraryAdapter(
    private val ctx: Context,
    private val items: List<LibraryEntry>
) : BaseAdapter() {

    var onOpen: ((LibraryEntry) -> Unit)? = null
    var onDelete: ((LibraryEntry) -> Unit)? = null

    private val inflater = LayoutInflater.from(ctx)

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val holder: VH
        val v: View
        if (convertView == null) {
            v = inflater.inflate(R.layout.item_library, parent, false)
            holder = VH(v)
            v.tag = holder
        } else {
            v = convertView
            holder = v.tag as VH
        }
        val e = items[position]
        holder.name.text = e.name
        val f = File(e.path)
        holder.size.text = if (f.exists()) Downloader.sizeLabel(f) else ""
        holder.open.setOnClickListener { onOpen?.invoke(e) }
        holder.del.setOnClickListener { onDelete?.invoke(e) }
        return v
    }

    class VH(v: View) {
        val name: TextView = v.findViewById(R.id.tv_lib_name)
        val size: TextView = v.findViewById(R.id.tv_lib_size)
        val open: View = v.findViewById(R.id.btn_lib_open)
        val del: View = v.findViewById(R.id.btn_lib_delete)
    }
}

/** ضبط ارتفاع GridView داخل ScrollView (عدد الصفوف × ارتفاع البطاقة) */
fun sizeGrid(grid: GridView, columns: Int, count: Int, rowHeightDp: Int) {
    if (count == 0) return
    val rows = (count + columns - 1) / columns
    val density = grid.resources.displayMetrics.density
    val h = ((rowHeightDp + 10) * rows * density).toInt()
    grid.layoutParams = grid.layoutParams.also { it.height = h }
}
