package dz.bacprep.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import java.util.Locale
import java.util.concurrent.Executors

/**
 * الإعدادات: الوضع الليلي، تحديث المحتوى من رابط JSON خارجي (أونلاين)،
 * تذكير المراجعة اليومي، حذف الملفات المُنزّلة، حول التطبيق.
 */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        Ui.padInsets(findViewById(R.id.root_settings), top = true, bottom = true)

        findViewById<TextView>(R.id.toolbar_title).text = getString(R.string.settings_title)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_action).visibility = View.GONE

        // ----- الوضع الليلي -----
        val swDark = findViewById<Switch>(R.id.sw_dark)
        swDark.isChecked = Prefs.isDark()
        swDark.setOnCheckedChangeListener { _, checked ->
            Prefs.setDark(checked)
            recreate()
        }

        // ----- رابط تحديث المحتوى -----
        val etRemote = findViewById<EditText>(R.id.et_remote_url)
        etRemote.setText(Prefs.remoteUrl())
        findViewById<Button>(R.id.btn_update_content).setOnClickListener {
            val url = etRemote.text.toString().trim()
            Prefs.setRemoteUrl(url)
            if (url.isBlank()) {
                Repository.resetToDefault(this)
                Ui.toast(this, "تمت العودة إلى المحتوى الافتراضي")
                return@setOnClickListener
            }
            Ui.toast(this, "جارٍ التحديث…")
            val executor = Executors.newSingleThreadExecutor()
            executor.execute {
                try {
                    val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 20000
                    conn.instanceFollowRedirects = true
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val ok = Repository.applyRemote(this, text)
                    runOnUiThread {
                        Ui.toast(this, if (ok) getString(R.string.settings_update_ok)
                                     else getString(R.string.settings_update_fail))
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        Ui.toast(this, getString(R.string.settings_update_fail))
                    }
                }
            }
        }

        // ----- مستودع GitHub -----
        val etGhRepo = findViewById<EditText>(R.id.et_github_repo)
        val etGhBranch = findViewById<EditText>(R.id.et_github_branch)
        val etGhToken = findViewById<EditText>(R.id.et_github_token)
        etGhRepo.setText(Prefs.ghRepo())
        etGhBranch.setText(Prefs.ghBranch().ifEmpty { "main" })
        if (Prefs.ghToken().isNotBlank()) etGhToken.setText("•••••••• (محفوظ)")
        findViewById<Button>(R.id.btn_github_sync).setOnClickListener {
            val repoInput = etGhRepo.text.toString().trim()
            val branch = etGhBranch.text.toString().trim().ifEmpty { "main" }
            if (repoInput.isEmpty()) {
                Ui.toast(this, "أدخل اسم المستودع أو رابطه أولاً")
                return@setOnClickListener
            }
            // الرمز: إدخال جديد يحدَّث، والنقاط تعني الإبقاء على المحفوظ
            val tokenInput = etGhToken.text.toString().trim()
            val token = if (tokenInput.startsWith("••")) Prefs.ghToken() else tokenInput
            Ui.toast(this, getString(R.string.settings_github_syncing))
            val executor = Executors.newSingleThreadExecutor()
            executor.execute {
                val res = GitHubSync.sync(this, repoInput, branch, token)
                runOnUiThread {
                    Ui.toast(this, res.message)
                }
            }
        }

        // ----- تذكير المراجعة -----
        val swReminder = findViewById<Switch>(R.id.sw_reminder)
        val tvTime = findViewById<TextView>(R.id.tv_reminder_time)
        swReminder.isChecked = Prefs.reminderOn()
        updateTimeLabel(tvTime)
        swReminder.setOnCheckedChangeListener { _, checked ->
            if (checked && Build.VERSION.SDK_INT >= 33) {
                val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 900)
                    Ui.toast(this, getString(R.string.settings_notification_perm))
                }
            }
            Prefs.setReminderOn(checked)
            Reminders.schedule(this)
        }
        tvTime.setOnClickListener {
            val h = Prefs.reminderHour()
            val m = Prefs.reminderMin()
            TimePickerDialog(this, { _, hh, mm ->
                Prefs.setReminderTime(hh, mm)
                updateTimeLabel(tvTime)
                if (Prefs.reminderOn()) Reminders.schedule(this)
            }, h, m, true).show()
        }

        // ----- حذف الملفات المُنزّلة -----
        findViewById<TextView>(R.id.btn_clear_downloads).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.settings_clear_downloads))
                .setMessage(getString(R.string.confirm_delete))
                .setPositiveButton(getString(R.string.delete)) { _, _ ->
                    Downloader.examsDir(this).listFiles()?.forEach { it.delete() }
                    Ui.toast(this, getString(R.string.settings_cleared))
                }
                .setNegativeButton(getString(R.string.cancel), null)
                .show()
        }

        // ----- حول التطبيق (مع رقم الإصدار) -----
        findViewById<TextView>(R.id.tv_about).text =
            getString(R.string.settings_about_body, getString(R.string.app_version))
    }

    private fun updateTimeLabel(tv: TextView) {
        val time = String.format(Locale.US, "%02d:%02d", Prefs.reminderHour(), Prefs.reminderMin())
        tv.text = getString(R.string.settings_reminder_time, time)
    }
}
