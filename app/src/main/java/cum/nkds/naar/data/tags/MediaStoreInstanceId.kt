package cum.nkds.naar.data.tags

import android.content.Context
import java.io.File
import java.util.UUID

/** An install-scoped namespace kept out of Android's user-data backup. */
object MediaStoreInstanceId {
    private const val FILE_NAME = "naar-media-store-instance-id"
    private val lock = Any()

    fun get(context: Context): String = synchronized(lock) {
        val file = File(context.noBackupFilesDir, FILE_NAME)
        val persisted = runCatching { file.takeIf { it.isFile }?.readText(Charsets.UTF_8)?.trim()?.let(::valid) }
            .getOrNull()
        if (persisted != null) return@synchronized persisted
        if (file.exists()) file.delete()

        val value = UUID.randomUUID().toString()
        val temporary = File(context.noBackupFilesDir, "$FILE_NAME.tmp")
        temporary.writeText(value, Charsets.UTF_8)
        if (!temporary.renameTo(file)) {
            temporary.delete()
            file.takeIf { it.isFile }?.readText(Charsets.UTF_8)?.trim()?.let(::valid)?.let { return@synchronized it }
            error("Could not persist this installation's MediaStore identity.")
        }
        value
    }

    private fun valid(value: String): String? = runCatching { UUID.fromString(value).toString() }.getOrNull()
}
