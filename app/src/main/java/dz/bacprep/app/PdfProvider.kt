package dz.bacprep.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * مزوّد داخلي خفيف (بدون مكتبات خارجية) يتيح فتح/مشاركة ملفات PDF
 * المخزّنة في مجلد التطبيق الخاص عبر تطبيقات أخرى.
 */
class PdfProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        // الشكل: content://dz.bacprep.app/pdf/<المسار المرمّز>
        val segments = uri.pathSegments
        if (segments.size < 2 || segments[0] != "pdf") throw FileNotFoundException(uri.toString())
        val path = java.net.URLDecoder.decode(segments.subList(1, segments.size).joinToString("/"), "UTF-8")
        val f = File(path)
        // لا نسمح إلا بالملفات داخل مجلدات التطبيق الخاصة
        val dir = context?.getExternalFilesDir(null)?.absolutePath ?: ""
        val filesDir = context?.filesDir?.absolutePath ?: ""
        if (!f.exists() || !(f.absolutePath.startsWith(dir) || f.absolutePath.startsWith(filesDir))) {
            throw FileNotFoundException(path)
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "application/pdf"

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?,
                        selectionArgs: Array<out String>?): Int = 0
}
