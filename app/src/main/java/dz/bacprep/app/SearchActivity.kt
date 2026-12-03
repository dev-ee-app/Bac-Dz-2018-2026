package dz.bacprep.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.text.Editable
import android.text.TextWatcher

/** البحث في جميع الموضوعات: مادة، شعبة، سنة */
class SearchActivity : Activity() {

    private lateinit var adapter: ExamAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)

        Ui.padInsets(findViewById(R.id.root_search), top = true, bottom = true, ime = true)

        findViewById<TextView>(R.id.toolbar_title).text = getString(R.string.search_title)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        adapter = ExamAdapter(this, emptyList())
        adapter.onItemClick = { ex ->
            val i = Intent(this, ExamDetailActivity::class.java)
            i.putExtra("examId", ex.id)
            startActivity(i)
        }
        findViewById<ListView>(R.id.list_results).adapter = adapter

        val et = findViewById<EditText>(R.id.et_query)
        et.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { runSearch(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { }
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { }
        })
        et.requestFocus()
    }

    private fun runSearch(q: String) {
        val results = if (q.isBlank()) emptyList() else Repository.search(q)
        adapter = ExamAdapter(this, results)
        adapter.onItemClick = { ex ->
            val i = Intent(this, ExamDetailActivity::class.java)
            i.putExtra("examId", ex.id)
            startActivity(i)
        }
        findViewById<ListView>(R.id.list_results).adapter = adapter
        val empty = results.isEmpty()
        findViewById<View>(R.id.list_results).visibility = if (empty) View.GONE else View.VISIBLE
        findViewById<View>(R.id.tv_empty_search).visibility = if (empty) View.VISIBLE else View.GONE
    }
}
