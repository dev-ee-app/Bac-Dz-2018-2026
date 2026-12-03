package dz.bacprep.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ListView
import android.widget.TextView

/** قائمة مهام المراجعة: إضافة، إتمام، حذف — محفوظة محلياً */
class TasksActivity : Activity() {

    private lateinit var adapter: TaskAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tasks)

        Ui.padInsets(findViewById(R.id.root_tasks), top = true, bottom = true, ime = true)

        findViewById<TextView>(R.id.toolbar_title).text = getString(R.string.tasks_title)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        adapter = TaskAdapter(
            Prefs.tasks(),
            onToggle = { pos, checked ->
                val list = Prefs.tasks()
                if (pos < list.size) {
                    list[pos] = Pair(list[pos].first, checked)
                    Prefs.saveTasks(list)
                }
            },
            onDelete = { pos ->
                val list = Prefs.tasks()
                if (pos < list.size) {
                    val text = list[pos].first
                    AlertDialog.Builder(this)
                        .setTitle(getString(R.string.delete))
                        .setMessage(text)
                        .setPositiveButton(getString(R.string.delete)) { _, _ ->
                            list.removeAt(pos)
                            Prefs.saveTasks(list)
                            refresh()
                        }
                        .setNegativeButton(getString(R.string.cancel), null)
                        .show()
                }
            }
        )
        val list = findViewById<ListView>(R.id.list_tasks)
        list.adapter = adapter

        findViewById<ImageButton>(R.id.btn_add_task).setOnClickListener { addTask() }
        val et = findViewById<EditText>(R.id.et_task)
        et.setOnEditorActionListener { _, _, _ ->
            addTask()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun addTask() {
        val et = findViewById<EditText>(R.id.et_task)
        val text = et.text.toString().trim()
        if (text.isEmpty()) return
        val list = Prefs.tasks()
        list.add(Pair(text, false))
        Prefs.saveTasks(list)
        et.setText("")
        refresh()
    }

    private fun refresh() {
        adapter = TaskAdapter(
            Prefs.tasks(),
            onToggle = { pos, checked ->
                val list = Prefs.tasks()
                if (pos < list.size) {
                    list[pos] = Pair(list[pos].first, checked)
                    Prefs.saveTasks(list)
                }
            },
            onDelete = { pos ->
                val list = Prefs.tasks()
                if (pos < list.size) {
                    list.removeAt(pos)
                    Prefs.saveTasks(list)
                    refresh()
                }
            }
        )
        findViewById<ListView>(R.id.list_tasks).adapter = adapter
        val tasks = Prefs.tasks()
        findViewById<View>(R.id.list_tasks).visibility = if (tasks.isEmpty()) View.GONE else View.VISIBLE
        findViewById<View>(R.id.tv_empty_tasks).visibility = if (tasks.isEmpty()) View.VISIBLE else View.GONE
    }
}
