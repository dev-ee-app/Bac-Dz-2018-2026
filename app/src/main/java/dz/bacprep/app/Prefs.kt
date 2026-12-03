package dz.bacprep.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * تخزين محلي دائم: المفضلة، المواد المُدرَسة، المهام، المكتبة، الإعدادات
 */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("bac_prefs", Context.MODE_PRIVATE)
    }

    // ----- المظهر -----
    fun isDark(): Boolean = sp.getBoolean("dark_mode", false)
    fun setDark(v: Boolean) = sp.edit().putBoolean("dark_mode", v).apply()

    // ----- تحديث المحتوى من رابط خارجي -----
    fun remoteUrl(): String = sp.getString("remote_url", "") ?: ""
    fun setRemoteUrl(v: String) = sp.edit().putString("remote_url", v).apply()

    // ----- مزامنة مستودع GitHub -----
    fun ghRepo(): String = sp.getString("gh_repo", GitHubSync.DEFAULT_REPO) ?: GitHubSync.DEFAULT_REPO
    fun setGhRepo(v: String) = sp.edit().putString("gh_repo", v).apply()
    fun ghBranch(): String = sp.getString("gh_branch", "main") ?: "main"
    fun setGhBranch(v: String) = sp.edit().putString("gh_branch", v).apply()
    fun ghToken(): String = sp.getString("gh_token", "") ?: ""
    fun setGhToken(v: String) = sp.edit().putString("gh_token", v).apply()

    // ----- المفضلة -----
    fun favorites(): MutableSet<String> =
        HashSet(sp.getStringSet("favorites", emptySet()) ?: emptySet())

    fun isFav(id: String): Boolean = favorites().contains(id)

    fun toggleFav(id: String): Boolean {
        val s = favorites()
        val added = if (s.contains(id)) { s.remove(id); false } else { s.add(id); true }
        sp.edit().putStringSet("favorites", s).apply()
        return added
    }

    // ----- المواد المُدرَسة -----
    fun done(): MutableSet<String> =
        HashSet(sp.getStringSet("done", emptySet()) ?: emptySet())

    fun isDone(id: String): Boolean = done().contains(id)

    fun toggleDone(id: String): Boolean {
        val s = done()
        val added = if (s.contains(id)) { s.remove(id); false } else { s.add(id); true }
        sp.edit().putStringSet("done", s).apply()
        return added
    }

    // ----- مهام المراجعة: [{"text": "...", "done": true}] -----
    fun tasksJson(): String = sp.getString("tasks", "[]") ?: "[]"

    fun setTasksJson(json: String) = sp.edit().putString("tasks", json).apply()

    fun tasks(): MutableList<Pair<String, Boolean>> {
        val list = mutableListOf<Pair<String, Boolean>>()
        try {
            val arr = JSONArray(tasksJson())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Pair(o.getString("text"), o.getBoolean("done")))
            }
        } catch (_: Exception) { }
        return list
    }

    fun saveTasks(list: List<Pair<String, Boolean>>) {
        val arr = JSONArray()
        for ((text, done) in list) {
            val o = JSONObject()
            o.put("text", text)
            o.put("done", done)
            arr.put(o)
        }
        setTasksJson(arr.toString())
    }

    // ----- المكتبة (ملفات PDF المستوردة): [{"name":"..","path":"..","ts":123}] -----
    fun libraryJson(): String = sp.getString("library", "[]") ?: "[]"

    fun setLibraryJson(json: String) = sp.edit().putString("library", json).apply()

    fun library(): MutableList<Triple<String, String, Long>> {
        val list = mutableListOf<Triple<String, String, Long>>()
        try {
            val arr = JSONArray(libraryJson())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Triple(o.getString("name"), o.getString("path"), o.optLong("ts", 0L)))
            }
        } catch (_: Exception) { }
        return list
    }

    fun addToLibrary(name: String, path: String) {
        val list = library()
        list.add(Triple(name, path, System.currentTimeMillis()))
        saveLibrary(list)
    }

    fun removeFromLibrary(path: String) {
        saveLibrary(library().filter { it.second != path })
    }

    fun saveLibrary(list: List<Triple<String, String, Long>>) {
        val arr = JSONArray()
        for ((name, path, ts) in list) {
            val o = JSONObject()
            o.put("name", name)
            o.put("path", path)
            o.put("ts", ts)
            arr.put(o)
        }
        setLibraryJson(arr.toString())
    }

    // ----- جلسات بومودورو المكتملة (تصفّر يومياً) -----
    fun pomodoroCycles(): Int {
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        if (sp.getString("pomo_date", "") != today) {
            sp.edit().putString("pomo_date", today).putInt("pomo_cycles", 0).apply()
            return 0
        }
        return sp.getInt("pomo_cycles", 0)
    }

    fun addPomodoroCycle() {
        pomodoroCycles() // يضمن تصفير اليوم
        sp.edit().putInt("pomo_cycles", sp.getInt("pomo_cycles", 0) + 1).apply()
    }

    // ----- تذكير المراجعة اليومي -----
    fun reminderOn(): Boolean = sp.getBoolean("reminder_on", false)
    fun setReminderOn(v: Boolean) = sp.edit().putBoolean("reminder_on", v).apply()
    fun reminderHour(): Int = sp.getInt("reminder_hour", 20)
    fun reminderMin(): Int = sp.getInt("reminder_min", 0)
    fun setReminderTime(h: Int, m: Int) = sp.edit().putInt("reminder_hour", h).putInt("reminder_min", m).apply()
}
