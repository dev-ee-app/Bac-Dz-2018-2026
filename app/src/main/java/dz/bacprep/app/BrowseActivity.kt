package dz.bacprep.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ListView
import android.widget.TextView

/**
 * شاشة التصفح: مادة ← سنة ← قائمة الموضوعات مع شارات (موضوع/حل/مُدرَس/أوفلاين).
 */
class BrowseActivity : Activity() {

    private lateinit var streamId: String
    private var selectedSubject: String? = null
    private var selectedYear: Int? = null

    private lateinit var adapter: ExamAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browse)

        Ui.padInsets(findViewById(R.id.toolbar), top = true)

        streamId = intent.getStringExtra("streamId") ?: Repository.content?.streams?.firstOrNull()?.id ?: ""
        if (Repository.streamById(streamId) == null) {
            finish(); return
        }
        val stream = Repository.streamById(streamId)!!

        findViewById<TextView>(R.id.toolbar_title).text = stream.name
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        val tvIcon = findViewById<TextView>(R.id.tv_browse_emoji)
        if (stream.icon.isNotBlank()) IconUtil.apply(tvIcon, stream.icon) else tvIcon.text = stream.emoji
        try { tvIcon.setTextColor(Color.parseColor(stream.color)) } catch (_: Exception) { }
        findViewById<TextView>(R.id.tv_browse_stream).text = stream.name

        adapter = ExamAdapter(this, emptyList())
        adapter.onItemClick = { ex ->
            val i = Intent(this, ExamDetailActivity::class.java)
            i.putExtra("examId", ex.id)
            startActivity(i)
        }
        val list = findViewById<ListView>(R.id.list_exams)
        list.adapter = adapter

        val gridSubjects = findViewById<GridView>(R.id.grid_subjects)
        gridSubjects.adapter = SubjectAdapter(this, streamId)
        sizeGrid(gridSubjects, 2, Repository.subjectsOf(streamId).size, 96)
        gridSubjects.setOnItemClickListener { _, _, pos, _ ->
            val subs = Repository.subjectsOf(streamId)
            if (pos < subs.size) {
                selectedSubject = subs[pos].id
                buildSubjectChips()
                buildYearChips()
                refreshList()
            }
        }

        buildSubjectChips()
        buildYearChips()
        refreshList()
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun chip(text: String, selected: Boolean): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 13f
        tv.setPadding(dp(16), dp(8), dp(16), dp(8))
        tv.gravity = Gravity.CENTER
        tv.background = getDrawable(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip)
        tv.setTextColor(if (selected) Color.WHITE else getColorCompat(R.attr.textMain))
        val lp = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.marginEnd = dp(8)
        tv.layoutParams = lp
        return tv
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    private fun getColorCompat(attr: Int): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(attr, tv, true)
        return tv.data
    }

    private fun buildSubjectChips() {
        val ll = findViewById<android.widget.LinearLayout>(R.id.ll_subjects)
        ll.removeAllViews()

        // أول شريحة في وضع القائمة: العودة لبطاقات المواد
        val chipBack = chip(getString(R.string.back_to_subjects), selectedSubject == null)
        chipBack.setOnClickListener { selectedSubject = null; buildSubjectChips(); refreshList() }
        ll.addView(chipBack)

        for (s in Repository.subjectsOf(streamId)) {
            val c = chip(s.name, selectedSubject == s.id)
            c.setOnClickListener { selectedSubject = s.id; buildSubjectChips(); refreshList() }
            ll.addView(c)
        }
    }

    private fun buildYearChips() {
        val ll = findViewById<android.widget.LinearLayout>(R.id.ll_years)
        ll.removeAllViews()

        val chipAll = chip(getString(R.string.filter_all), selectedYear == null)
        chipAll.setOnClickListener { selectedYear = null; buildYearChips(); refreshList() }
        ll.addView(chipAll)

        for (y in Repository.yearsOf(streamId)) {
            val c = chip(y.toString(), selectedYear == y)
            c.setOnClickListener { selectedYear = y; buildYearChips(); refreshList() }
            ll.addView(c)
        }
    }

    private fun refreshList() {
        val gridSubjects = findViewById<GridView>(R.id.grid_subjects)
        val chipsRow = findViewById<View>(R.id.scroll_subjects)
        val yearsRow = findViewById<View>(R.id.scroll_years)

        // وضع المواد: بطاقات مواد هذه الشعبة فقط (حتى اختيار مادة)
        if (selectedSubject == null) {
            gridSubjects.visibility = View.VISIBLE
            chipsRow.visibility = View.GONE
            yearsRow.visibility = View.GONE
            findViewById<ListView>(R.id.list_exams).visibility = View.GONE
            findViewById<View>(R.id.tv_empty_browse).visibility = View.GONE
            return
        }

        // وضع المادة: قائمة موضوعات المادة المختارة فقط مع فلتر السنوات
        gridSubjects.visibility = View.GONE
        chipsRow.visibility = View.VISIBLE
        yearsRow.visibility = View.VISIBLE

        val exams = Repository.examsOf(streamId, selectedSubject, null).filter {
            selectedYear == null || it.year == selectedYear
        }
        adapter = ExamAdapter(this, exams)
        adapter.onItemClick = { ex ->
            val i = Intent(this, ExamDetailActivity::class.java)
            i.putExtra("examId", ex.id)
            startActivity(i)
        }
        findViewById<ListView>(R.id.list_exams).adapter = adapter
        findViewById<ListView>(R.id.list_exams).visibility =
            if (exams.isEmpty()) View.GONE else View.VISIBLE
        findViewById<View>(R.id.tv_empty_browse).visibility =
            if (exams.isEmpty()) View.VISIBLE else View.GONE
    }
}
