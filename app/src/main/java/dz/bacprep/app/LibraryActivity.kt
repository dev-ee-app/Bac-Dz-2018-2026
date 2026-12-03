package dz.bacprep.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import java.io.File

/** مكتبتي: الملفات المُنزّلة + ملفات PDF المستوردة من الجهاز (SAF — بدون صلاحيات تخزين) */
class LibraryActivity : Activity() {

    private val importCode = 501

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_library)

        Ui.padInsets(findViewById(R.id.root_library), top = true, bottom = true)

        findViewById<TextView>(R.id.toolbar_title).text = getString(R.string.library_title)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        findViewById<Button>(R.id.btn_import).setOnClickListener {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/pdf"
            try {
                startActivityForResult(i, importCode)
            } catch (_: Exception) {
                Ui.toast(this, "لا يوجد تطبيق ملفات")
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == importCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            importPdf(uri)
        }
    }

    private fun importPdf(uri: Uri) {
        try {
            val dir = File(filesDir, "library")
            if (!dir.exists()) dir.mkdirs()
            // اسم الملف من الـ URI إن أمكن
            var name = "مستند.pdf"
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) {
                    val n = c.getString(idx)
                    if (!n.isNullOrBlank()) name = n
                }
            }
            val target = File(dir, "${System.currentTimeMillis()}_$name")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("cannot open")
            Prefs.addToLibrary(name, target.absolutePath)
            Ui.toast(this, getString(R.string.library_imported))
            refresh()
        } catch (_: Exception) {
            Ui.toast(this, getString(R.string.error_pdf))
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun entries(): List<LibraryEntry> {
        val list = mutableListOf<LibraryEntry>()
        // الملفات المُنزّلة من التطبيق
        Downloader.examsDir(this).listFiles()?.sortedByDescending { it.lastModified() }?.forEach { f ->
            if (f.isFile && f.name.endsWith(".pdf")) list.add(LibraryEntry(f.nameWithoutExtension, f.absolutePath))
        }
        // الملفات المستوردة
        for ((name, path, _) in Prefs.library()) {
            if (File(path).exists()) list.add(LibraryEntry(name, path))
        }
        return list
    }

    private fun refresh() {
        val items = entries()
        val adapter = LibraryAdapter(this, items)
        adapter.onOpen = { e ->
            val f = File(e.path)
            if (f.exists()) Downloader.openInApp(this, f, e.name)
        }
        adapter.onDelete = { e ->
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.delete))
                .setMessage(getString(R.string.confirm_delete))
                .setPositiveButton(getString(R.string.delete)) { _, _ ->
                    File(e.path).delete()
                    Prefs.removeFromLibrary(e.path)
                    refresh()
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
        }
        findViewById<ListView>(R.id.list_library).adapter = adapter
        val empty = items.isEmpty()
        findViewById<View>(R.id.list_library).visibility = if (empty) View.GONE else View.VISIBLE
        findViewById<View>(R.id.tv_empty_library).visibility = if (empty) View.VISIBLE else View.GONE
    }
}
