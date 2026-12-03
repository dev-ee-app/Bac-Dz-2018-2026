package dz.bacprep.app

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.widget.Toast

/** أدوات مشتركة: الثيم والحواف والإشعارات المصغّرة */
object Ui {

    /** تطبيق الثيم (نهاري/ليلي) قبل setContentView */
    fun applyTheme(activity: Activity) {
        activity.setTheme(if (Prefs.isDark()) R.style.AppTheme_Dark else R.style.AppTheme)
    }

    /**
     * حشو الحواف للشاشات الكاملة.
     * أندرويد 15+ (targetSdk 35+) يفرض عرض التطبيق خلف شريطي الحالة والتنقل،
     * لذا نضيف الحشو المناسب يدوياً فقط على الأجهزة المتأثرة.
     */
    fun padInsets(v: View, top: Boolean = false, bottom: Boolean = false, ime: Boolean = false) {
        if (Build.VERSION.SDK_INT < 35) return
        v.setOnApplyWindowInsetsListener { view, insets ->
            var mask = WindowInsets.Type.systemBars()
            if (ime) mask = mask or WindowInsets.Type.ime()
            val bars = insets.getInsets(mask)
            view.setPadding(
                view.paddingLeft,
                if (top) bars.top else view.paddingTop,
                view.paddingRight,
                if (bottom) bars.bottom else view.paddingBottom
            )
            insets
        }
    }

    fun toast(activity: Activity, msg: String) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
    }

    /** نسخة شبه شفافة من لون (للخلفيات) */
    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
}
