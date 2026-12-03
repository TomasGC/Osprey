package app.osprey.android.filesystem

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.documentfile.provider.DocumentFile

// The columns of a listing, in the order they are read back; the id comes first in every query of the children.
private val COLUMNS = arrayOf(
    Document.COLUMN_DOCUMENT_ID,
    Document.COLUMN_DISPLAY_NAME,
    Document.COLUMN_MIME_TYPE,
    Document.COLUMN_SIZE,
)
private const val ID = 0
private const val NAME = 1
private const val MIME_TYPE = 2
private const val SIZE = 3

/** What one row of a folder listing says about a child; a column the provider leaves empty is null. */
internal data class ChildDocument(val uri: Uri, val name: String?, val mimeType: String?, val size: Long?) {
    val isDirectory: Boolean get() = mimeType == Document.MIME_TYPE_DIR
}

/**
 * Every child of this tree document, asked in one query. Asking each child for its name, type and size costs one
 * provider call each, so it grew with the folder (#86, #162, #166). Throws when the provider does not answer.
 */
internal fun DocumentFile.childDocuments(resolver: ContentResolver): List<ChildDocument> =
    queryChildren(resolver, COLUMNS) { uri, row ->
        val size = if (row.isNull(SIZE)) null else row.getLong(SIZE)
        ChildDocument(uri, row.getString(NAME), row.getString(MIME_TYPE), size)
    }

/** The name of every child of this tree document, by its URI: no more is asked than a name check needs. */
internal fun DocumentFile.queryChildNames(resolver: ContentResolver): Map<Uri, String> =
    queryChildren(resolver, arrayOf(COLUMNS[ID], COLUMNS[NAME])) { uri, row -> uri to row.getString(NAME).orEmpty() }
        .toMap()

private fun <T> DocumentFile.queryChildren(
    resolver: ContentResolver,
    columns: Array<String>,
    read: (Uri, Cursor) -> T,
): List<T> {
    val folder = uri
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getDocumentId(folder))
    val cursor = resolver.query(children, columns, null, null, null) ?: error("cannot list $folder")
    return cursor.use {
        buildList {
            while (it.moveToNext()) {
                add(read(DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(ID)), it))
            }
        }
    }
}
