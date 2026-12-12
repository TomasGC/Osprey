package app.osprey.android.filesystem

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.osprey.filesystem.FileHandle

/**
 * Real [FileHandle]: a Storage Access Framework [DocumentFile]. A listed entry's document is built only when something
 * touches it, since building one from its URI asks the package manager, once per file (#166).
 *
 * Two handles of the same document URI are equal (#181), as two paths are on the desktop: the same folder listed again
 * is still the folder a scan was made in. Comparing them builds no document.
 */
class AndroidFileHandle private constructor(
    private val uri: Uri,
    private val document: Lazy<DocumentFile>,
    private val listedIn: DocumentFile?,
) : FileHandle {

    constructor(documentFile: DocumentFile) : this(documentFile.uri, lazyOf(documentFile), null)

    val documentFile: DocumentFile get() = document.value

    /** The folder holding this document, where it is known: a document built from its URI does not know it. */
    val parent: DocumentFile? get() = listedIn ?: documentFile.parentFile

    override fun equals(other: Any?): Boolean = other is AndroidFileHandle && other.uri == uri

    override fun hashCode(): Int = uri.hashCode()

    internal companion object {
        /** The child of [folder] at [uri], a URI of the same tree. */
        fun listed(context: Context, folder: DocumentFile, uri: Uri): AndroidFileHandle =
            AndroidFileHandle(uri, lazy { documentAt(context, uri) }, folder)

        // The library falls back to the tree's root for a URI it does not take for a document: never act on that.
        private fun documentAt(context: Context, uri: Uri): DocumentFile {
            val document = DocumentFile.fromTreeUri(context, uri)
            check(document != null && document.uri == uri) { "cannot open $uri" }
            return document
        }
    }
}
