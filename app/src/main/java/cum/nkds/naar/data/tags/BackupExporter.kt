package cum.nkds.naar.data.tags

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

class BackupExporter(private val context: Context, private val repository: TagRepository) {
    suspend fun export(uri: Uri): TagSnapshot = withContext(Dispatchers.IO) {
        val temporary = File.createTempFile("tag-export-", ".json", context.cacheDir)
        try {
            val snapshot = repository.snapshot()
            val coroutine = currentCoroutineContext()
            temporary.bufferedWriter(Charsets.UTF_8).use { writer ->
                BackupCodec.write(snapshot, writer) { coroutine.ensureActive() }
            }
            // Apply the importer's format and size checks before publishing the backup.
            temporary.bufferedReader(Charsets.UTF_8).use { reader ->
                BackupCodec.read(reader) { coroutine.ensureActive() }
            }
            coroutine.ensureActive()
            // Serialize a consistent, complete snapshot before touching the destination.
            requireNotNull(context.contentResolver.openOutputStream(uri, "wt")) { "Could not write the selected document." }.use { output ->
                temporary.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutine.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                }
            }
            snapshot
        } catch (error: Exception) {
            // This URI came from CreateDocument for this export. Remove a partial document
            // where its provider supports deletion; the Room database is never modified.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            throw error
        } finally {
            temporary.delete()
        }
    }
}
