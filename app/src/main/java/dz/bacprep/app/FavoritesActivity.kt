package dz.bacprep.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ListView
import android.widget.TextView

/** قائمة المفضلة */
class FavoritesActivity : Activity() {

    private lateinit var adapter: ExamAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorites)

        Ui.padInsets(findViewById(R.id.root_favorites), top = true, bottom = true)

        findViewById<TextView>(R.id.toolbar_title).text = getString(R.string.favorites_title)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        adapter = ExamAdapter(this, emptyList())
        adapter.onItemClick = { ex ->
            val i = Intent(this, ExamDetailActivity::class.java)
            i.putExtra("examId", ex.id)
            startActivity(i)
        }
        findViewById<ListView>(R.id.list_favorites).adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        val favs = Repository.favoriteExams()
        adapter = ExamAdapter(this, favs)
        adapter.onItemClick = { ex ->
            val i = Intent(this, ExamDetailActivity::class.java)
            i.putExtra("examId", ex.id)
            startActivity(i)
        }
        findViewById<ListView>(R.id.list_favorites).adapter = adapter
        val empty = favs.isEmpty()
        findViewById<View>(R.id.list_favorites).visibility = if (empty) View.GONE else View.VISIBLE
        findViewById<View>(R.id.tv_empty_favorites).visibility = if (empty) View.VISIBLE else View.GONE
    }
}
