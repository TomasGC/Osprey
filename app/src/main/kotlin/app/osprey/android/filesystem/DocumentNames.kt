package app.osprey.android.filesystem

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.documentfile.provider.DocumentFile
import app.osprey.filesystem.ProviderRename

// The shared storage takes names that differ only by case for one name, and `findFile` compares them exactly (#132).
// A lookup asks the provider once for every name: listing the children and asking each for its name costs one provider
// call per child, so it grew with the folder (#86, #162).

/** The child called [name], or else one whose name differs only by case. */
internal fun DocumentFile.childIgnoringCase(name: String, resolver: ContentResolver): DocumentFile? {
    val names = childNames(resolver).entries
    val found = names.firstOrNull { it.value == name }
        ?: names.firstOrNull { it.value.equals(name, ignoreCase = true) }
        ?: return null
    // The listing asks for ids only: one more call, and the document it gives knows its parent.
    return listFiles().firstOrNull { it.uri == found.key } ?: error("cannot find ${found.value} in $uri")
}

/** Whether a child is called [name], in any case. The child at [except] does not count. */
internal fun DocumentFile.hasChildNamed(name: String, resolver: ContentResolver, except: Uri? = null): Boolean =
    childNames(resolver).any { it.key != except && it.value.equals(name, ignoreCase = true) }

/**
 * The child with the document id of [moved]. `DocumentFile.fromSingleUri` would wrap [moved] in a document whose
 * `renameTo` always throws, so the moved file is picked from its new folder, by id and not by name.
 */
internal fun DocumentFile.childMovedTo(moved: Uri): DocumentFile? {
    val id = DocumentsContract.getDocumentId(moved)
    return listFiles().firstOrNull { DocumentsContract.getDocumentId(it.uri) == id }
}

/** The name of every child, by its URI. */
private fun DocumentFile.childNames(resolver: ContentResolver): Map<Uri, String> {
    // A plain folder (a file: document, as the tests use in the app's cache) has no provider: listing it is free.
    if (!DocumentsContract.isTreeUri(uri)) return listFiles().associate { it.uri to it.name.orEmpty() }
    val folder = uri
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getDocumentId(folder))
    val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME)
    val cursor = resolver.query(children, columns, null, null, null) ?: error("cannot list $folder")
    return cursor.use {
        buildMap {
            while (it.moveToNext()) {
                put(DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(0)), it.getString(1).orEmpty())
            }
        }
    }
}

/** Renames this document, never accepting another name than the one asked for. */
internal fun DocumentFile.renaming(): ProviderRename = ProviderRename({ name.orEmpty() }, ::renameTo)
