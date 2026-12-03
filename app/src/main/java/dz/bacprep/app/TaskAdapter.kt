package dz.bacprep.app

import android.content.Context
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.TextView

/** محوّل قائمة المهام */
class TaskAdapter(
    private val items: List<Pair<String, Boolean>>,
    private val onToggle: (position: Int, checked: Boolean) -> Unit,
    private val onDelete: (position: Int) -> Unit
) : BaseAdapter() {

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val holder: VH
        val v: View
        if (convertView == null) {
            v = LayoutInflater.from(parent.context).inflate(R.layout.item_task, parent, false)
            holder = VH(v)
            v.tag = holder
        } else {
            v = convertView
            holder = v.tag as VH
        }
        val (text, done) = items[position]
        holder.cb.setOnCheckedChangeListener(null)
        holder.cb.isChecked = done
        holder.tv.text = text
        holder.tv.paintFlags = if (done)
            holder.tv.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else
            holder.tv.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        holder.tv.setTextColor(
            if (done) 0xFF94A3B8.toInt() else holder.tv.context.getColorCompat(R.attr.textMain)
        )
        holder.cb.setOnCheckedChangeListener { _, checked -> onToggle(position, checked) }
        holder.del.setOnClickListener { onDelete(position) }
        return v
    }

    class VH(v: View) {
        val cb: CheckBox = v.findViewById(R.id.cb_task)
        val tv: TextView = v.findViewById(R.id.tv_task)
        val del: ImageButton = v.findViewById(R.id.btn_del_task)
    }
}

/** قراءة لون من سمات الثيم */
fun android.content.Context.getColorCompat(attr: Int): Int {
    val tv = android.util.TypedValue()
    theme.resolveAttribute(attr, tv, true)
    return tv.data
}
