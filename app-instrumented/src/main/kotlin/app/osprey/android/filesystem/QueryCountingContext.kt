package app.osprey.android.filesystem

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import androidx.core.os.BundleCompat

private const val COUNTING_AUTHORITY = "app.osprey.instrumented.counting"

/**
 * A [Context] whose resolver counts the queries a [androidx.documentfile.provider.DocumentFile] sends to the real
 * provider, and sends everything on to it unchanged. A document built from it keeps this context, so a test can
 * say how many provider calls an operation costs, which does not depend on the speed of the device (#86).
 * It also counts the lookups of the package manager, and lets a test change what the provider answers (#166).
 */
internal class QueryCountingContext(base: Context) : ContextWrapper(base) {

    /** The queries sent through this context's resolver so far. */
    var queries = 0
        private set

    /** The times the package manager was asked for through this context so far. */
    var packageLookups = 0
        private set

    /** What a query answers, given its URI and the real provider's cursor: unchanged unless a test says otherwise. */
    var answer: (Uri, Cursor?) -> Cursor? = { _, cursor -> cursor }

    /** What a provider call such as a move answers, given its method: unchanged unless a test says otherwise. */
    var callAnswer: (String, Bundle?) -> Bundle? = { _, answer -> answer }

    /** From now on a move says the file is the document [idFor] gives for the id the real provider answers. */
    fun answerMovesWith(idFor: (String) -> String) {
        callAnswer = { method, answer ->
            val moved = answer?.let { BundleCompat.getParcelable(it, "uri", Uri::class.java) }
            if (answer != null && moved != null && method.endsWith("moveDocument")) {
                val id = idFor(DocumentsContract.getDocumentId(moved))
                answer.putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(moved, id))
            }
            answer
        }
    }

    private val real: ContentResolver = base.contentResolver

    private val counting: ContentResolver = ContentResolver.wrap(
        object : ContentProvider() {
            override fun onCreate() = true

            override fun query(
                uri: Uri,
                projection: Array<String>?,
                selection: String?,
                selectionArgs: Array<String>?,
                sortOrder: String?,
            ): Cursor? {
                queries++
                return answer(uri, real.query(uri, projection, selection, selectionArgs, sortOrder))
            }

            override fun call(authority: String, method: String, arg: String?, extras: Bundle?): Bundle? =
                callAnswer(method, real.call(Uri.parse("content://$authority"), method, arg, extras))

            override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = real.openFileDescriptor(uri, mode)

            override fun getType(uri: Uri): String? = real.getType(uri)

            override fun insert(uri: Uri, values: ContentValues?): Uri? = error("not used by documents")

            override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int =
                error("not used by documents")

            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int =
                error("not used by documents")
        }.also {
            it.attachInfo(base, ProviderInfo().apply { authority = COUNTING_AUTHORITY; exported = true })
        },
    )

    override fun getContentResolver(): ContentResolver = counting

    override fun getPackageManager(): PackageManager {
        packageLookups++
        return super.getPackageManager()
    }

    fun resetQueries() {
        queries = 0
        packageLookups = 0
    }
}
