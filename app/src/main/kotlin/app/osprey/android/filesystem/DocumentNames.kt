package app.osprey.android.filesystem

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import app.osprey.filesystem.ProviderRename

// The shared storage takes names that differ only by case for one name, and `findFile` compares them exactly (#132).
// A lookup asks the provider once for every name: listing the children and asking each for its name costs one provider
// call per child, so it grew with the folder (#86, #162).

/** The child of [folder] called [name], or else one whose name differs only by case. */
internal fun Context.childIgnoringCase(folder: DocumentFile, name: String): AndroidFileHandle? {
    val names = folder.childNames(contentResolver).entries
    val found = names.firstOrNull { it.value == name }
        ?: names.firstOrNull { it.value.equals(name, ignoreCase = true) }
        ?: return null
    return childAt(folder, found.key)
}

/**
 * The document [moved] now in [folder]. It keeps the id the move returns, and its URI is built again in the tree of
 * [folder], so nothing is listed to find it (#165). The document is asked for once: a move is not done until the
 * storage shows the file there.
 */
internal fun Context.movedInto(folder: DocumentFile, moved: Uri): AndroidFileHandle {
    val document = DocumentsContract.buildDocumentUriUsingTree(folder.uri, DocumentsContract.getDocumentId(moved))
    check(isThere(document)) { "move produced no document" }
    return childAt(folder, document)
}

// One query on the document itself. A provider refuses one it does not have, or one outside the granted tree.
@Suppress("TooGenericExceptionCaught") // a provider can throw any runtime exception
private fun Context.isThere(document: Uri): Boolean =
    try {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID)
        contentResolver.query(document, columns, null, null, null)?.use { it.moveToFirst() } == true
    } catch (e: Exception) {
        Log.w(LOG_TAG, "cannot find $document", e)
        false
    }

private fun Context.childAt(folder: DocumentFile, child: Uri): AndroidFileHandle =
    // A plain folder (a file: document) builds no document from a URI: take it from the listing, which is free there.
    if (DocumentsContract.isTreeUri(folder.uri)) AndroidFileHandle.listed(this, folder, child)
    else AndroidFileHandle(folder.listFiles().single { it.uri == child })

/** Whether a child is called [name], in any case. The child at [except] does not count. */
internal fun DocumentFile.hasChildNamed(name: String, resolver: ContentResolver, except: Uri? = null): Boolean =
    childNames(resolver).any { it.key != except && it.value.equals(name, ignoreCase = true) }

/** The name of every child, by its URI. */
internal fun DocumentFile.childNames(resolver: ContentResolver): Map<Uri, String> {
    // A plain folder (a file: document, as the tests use in the app's cache) has no provider: listing it is free.
    if (!DocumentsContract.isTreeUri(uri)) return listFiles().associate { it.uri to it.name.orEmpty() }
    return queryChildNames(resolver)
}

/** Renames this document, never accepting another name than the one asked for. */
internal fun DocumentFile.renaming(): ProviderRename = ProviderRename({ name.orEmpty() }, ::renameTo)
