package dz.bacprep.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView

/**
 * الشاشة الرئيسية: ترحيب، إحصائيات التقدم، بحث، الشعب، أدوات الدراسة، وشريط تنقل سفلي.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        Ui.padInsets(findViewById(R.id.header_main), top = true)
        Ui.padInsets(findViewById(R.id.nav_bar), bottom = true)

        setupNav()
        setupContent()
        autoSyncFromGitHub()

        findViewById<View>(R.id.click_search).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }
    }

    /**
     * مزامنة صامتة من مستودع GitHub عند التشغيل: تحدّث قائمة الموضوعات
     * تلقائياً إن توفر اتصال، وتبقى بلا أثر إن فشلت (البيانات المضمّنة تعمل).
     */
    private fun autoSyncFromGitHub() {
        val before = Repository.content?.exams?.size ?: 0
        java.util.concurrent.Executors.newSingleThreadExecutor().execute {
            val repo = Prefs.ghRepo().ifBlank { GitHubSync.DEFAULT_REPO }
            val res = GitHubSync.sync(this, repo, Prefs.ghBranch().ifBlank { "main" }, Prefs.ghToken())
            if (res.ok) {
                val after = Repository.content?.exams?.size ?: 0
                runOnUiThread { if (after != before) refreshStats() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStats()
    }

    private fun refreshStats() {
        val total = Repository.content?.exams?.size ?: 0
        val done = Prefs.done().count { Repository.examById(it) != null }
        val fav = Prefs.favorites().count { Repository.examById(it) != null }
        findViewById<TextView>(R.id.tv_stats).text =
            "مُدرَس: $done • المفضلة: $fav • الموضوعات: $total"
    }

    private fun setupNav() {
        // تمييز تبويب الرئيسية
        findViewById<ImageView>(R.id.nav_home_icon).setColorFilter(getColor(R.color.primary))
        findViewById<TextView>(R.id.nav_home_label).setTextColor(getColor(R.color.primary))

        findViewById<View>(R.id.nav_home).setOnClickListener { /* الشاشة الحالية */ }
        findViewById<View>(R.id.nav_browse).setOnClickListener {
            val i = Intent(this, BrowseActivity::class.java)
            i.putExtra("streamId", Repository.content?.streams?.firstOrNull()?.id ?: "")
            startActivity(i)
        }
        findViewById<View>(R.id.nav_favorites).setOnClickListener {
            startActivity(Intent(this, FavoritesActivity::class.java))
        }
        findViewById<View>(R.id.nav_library).setOnClickListener {
            startActivity(Intent(this, LibraryActivity::class.java))
        }
        findViewById<View>(R.id.nav_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun setupContent() {
        val gridStreams = findViewById<GridView>(R.id.grid_streams)
        val gridTools = findViewById<GridView>(R.id.grid_tools)

        val streams = Repository.content?.streams ?: emptyList()
        gridStreams.adapter = StreamAdapter(this)
        sizeGrid(gridStreams, 3, streams.size, 118)
        gridStreams.setOnItemClickListener { _, _, pos, _ ->
            val s = streams[pos]
            val i = Intent(this, BrowseActivity::class.java)
            i.putExtra("streamId", s.id)
            startActivity(i)
        }

        val tools = listOf(
            ToolItem(getString(R.string.tool_pomodoro), R.drawable.ic_clock),
            ToolItem(getString(R.string.tool_tasks), R.drawable.ic_tasks),
            ToolItem(getString(R.string.tool_library), R.drawable.ic_folder),
            ToolItem(getString(R.string.tool_favorites), R.drawable.ic_star)
        )
        gridTools.adapter = ToolAdapter(this, tools)
        sizeGrid(gridTools, 4, tools.size, 96)
        gridTools.setOnItemClickListener { _, _, pos, _ ->
            when (pos) {
                0 -> startActivity(Intent(this, PomodoroActivity::class.java))
                1 -> startActivity(Intent(this, TasksActivity::class.java))
                2 -> startActivity(Intent(this, LibraryActivity::class.java))
                3 -> startActivity(Intent(this, FavoritesActivity::class.java))
            }
        }
    }
}
