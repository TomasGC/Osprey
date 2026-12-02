package app.osprey.android.filesystem

import android.content.ContentResolver
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.documentfile.provider.DocumentFile
import app.osprey.filesystem.ProviderRename

// The shared storage takes names that differ only by case for one name, and `findFile` compares them exactly (#132).

/** The child called [name], or else one whose name differs only by case. */
internal fun DocumentFile.findIgnoringCase(name: String): DocumentFile? {
    val children = listFiles().map { it to it.name }
    val found = children.firstOrNull { it.second == name }
        ?: children.firstOrNull { it.second.equals(name, ignoreCase = true) }
    return found?.first
}

/**
 * Whether a child is called [name], in any case. One query for every name: listing the children and asking each for
 * its name costs one provider call per child, so a lookup grew with the folder (#86).
 */
internal fun DocumentFile.hasChildNamed(name: String, resolver: ContentResolver): Boolean {
    // A plain folder (a file: document, as the tests use in the app's cache) has no provider: listing it is free.
    if (!DocumentsContract.isTreeUri(uri)) return listFiles().any { it.name.equals(name, ignoreCase = true) }
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
    val cursor = resolver.query(children, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
        ?: error("cannot list $uri")
    cursor.use {
        while (it.moveToNext()) {
            if (it.getString(0).equals(name, ignoreCase = true)) return true
        }
    }
    return false
}

/** Whether a child other than [document] is called [name], in any case. */
internal fun DocumentFile.hasOther(name: String, document: DocumentFile): Boolean =
    listFiles().any { it.uri != document.uri && it.name.equals(name, ignoreCase = true) }

/** Renames this document, never accepting another name than the one asked for. */
internal fun DocumentFile.renaming(): ProviderRename = ProviderRename({ name.orEmpty() }, ::renameTo)
