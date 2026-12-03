package dz.bacprep.app

/** شعبة البكالوريا */
data class Stream(
    val id: String,
    val name: String,
    val emoji: String,
    val color: String,
    val icon: String = ""
)

/** مادة داخل شعبة */
data class Subject(
    val id: String,
    val streamId: String,
    val name: String,
    val emoji: String,
    val icon: String = ""
)

/** موضوع بكالوريا (امتحان) مع الحل النموذجي */
data class Exam(
    val id: String,
    val year: Int,
    val session: String,
    val streamId: String,
    val subjectId: String,
    val pdfUrl: String,
    val solutionUrl: String
)

/** المحتوى الكامل للتطبيق (يأتي من assets أو من رابط تحديث خارجي) */
data class Content(
    val updated: String,
    val contentVersion: Int,
    val streams: List<Stream>,
    val subjects: List<Subject>,
    val exams: List<Exam>
)
