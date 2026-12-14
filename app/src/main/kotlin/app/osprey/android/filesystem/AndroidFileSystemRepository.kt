package app.osprey.android.filesystem

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import app.osprey.filesystem.ChannelRange
import app.osprey.filesystem.ContentReplacer
import app.osprey.filesystem.DirectoryNotEmptyException
import app.osprey.filesystem.FileAlreadyExistsException
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.filesystem.FileTransfer
import app.osprey.filesystem.FileTimestamps
import app.osprey.filesystem.ProviderMove
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant

internal const val LOG_TAG = "OspreyFiles"

/**
 * Real [FileSystemRepository] over the Storage Access Framework -- confirmed at interactive-UI
 * latency for hundreds of files by #9's spike (list 120 files: 133ms cold / 46ms warm; rename
 * 58ms; move 52ms). Every operation works off a [DocumentFile] reached from a persisted tree
 * [Uri] (the user-granted library folder, constructed by #14's folder picker via
 * `DocumentFile.fromTreeUri`), never a raw path.
 *
 * Created-time has no SAF equivalent at all (no such [DocumentsContract] column exists), and
 * [writeTimestamps] is a confirmed, documented no-op (#13): #9's finding #2 (a raw path recovers
 * for primary storage) resolves a real, *existing* `java.io.File`, but scoped storage (API 29+,
 * this app's targetSdk) blocks direct file writes to it regardless -- `canWrite()` is false and
 * `setLastModified()` returns false, confirmed on a real device/emulator, not assumed. There is
 * no other SAF-level API to set modified-time, so this never becomes a crash; it is always a
 * silent no-op, surfaced as user-facing copy in #14 rather than attempted here.
 */
class AndroidFileSystemRepository(
    private val context: Context,
    transfer: FileTransfer = AndroidFileTransfer(context),
    replacer: ContentReplacer = AndroidContentReplacer(context, transfer),
) : FileSystemRepository, FileTransfer by transfer, ContentReplacer by replacer {

    override fun list(folder: FileHandle): List<FileEntry> {
        val doc = folder.documentFile()
        if (!doc.isDirectory) return emptyList()
        // A plain folder (a file: document, as the tests use in the app's cache) has no provider to ask.
        if (!DocumentsContract.isTreeUri(doc.uri)) return doc.listFiles().map { it.toEntry() }
        return context.listedEntries(doc)
    }

    override fun rename(entry: FileHandle, newName: String): FileHandle {
        val doc = entry.documentFile()
        val taken = doc.name == newName ||
            entry.parentDocument()?.hasChildNamed(newName, context.contentResolver, except = doc.uri) == true
        if (taken) {
            throw FileAlreadyExistsException("$newName already exists")
        }
        doc.renaming().to(newName)
        // The same document under its new name, and still in the same folder.
        return entry
    }

    override fun move(entry: FileHandle, destFolder: FileHandle, newName: String?): FileHandle {
        val doc = entry.documentFile()
        val destDoc = destFolder.documentFile()
        val name = doc.name.orEmpty()
        val targetName = newName ?: name
        if (destDoc.hasChildNamed(targetName, context.contentResolver)) {
            throw FileAlreadyExistsException("$targetName already exists in ${destDoc.name}")
        }
        val sourceParent = entry.parentDocument() ?: error("cannot move $name: no parent")
        // Renames happen on `doc` while it is still the tree-rooted DocumentFile of `entry`, or on the one
        // picked in `destDoc` afterwards.
        lateinit var movedUri: Uri
        val moved by lazy { context.movedInto(destDoc, movedUri) }
        ProviderMove(
            renameSource = { doc.renaming().to(it) },
            move = {
                movedUri =
                    DocumentsContract.moveDocument(context.contentResolver, doc.uri, sourceParent.uri, destDoc.uri)
                        ?: error("move failed: $name -> ${destDoc.name}")
            },
            renameMoved = { moved.documentFile.renaming().to(it) },
        ).run(name, targetName) {
            sourceParent.hasChildNamed(targetName, context.contentResolver, except = doc.uri)
        }
        return moved
    }

    override fun createFolder(parent: FileHandle, name: String): FileHandle {
        val parentDoc = parent.documentFile()
        val existing = context.childIgnoringCase(parentDoc, name)
        if (existing != null) {
            if (existing.documentFile.isDirectory) return existing
            throw FileAlreadyExistsException("$name already exists as a file")
        }
        val created = parentDoc.createDirectory(name) ?: error("createFolder failed: $name")
        return AndroidFileHandle(created)
    }

    override fun deleteEmptyFolder(folder: FileHandle) {
        val doc = folder.documentFile()
        if (context.mayHaveChildren(doc)) {
            throw DirectoryNotEmptyException("folder is not empty: ${doc.name}")
        }
        check(doc.delete()) { "delete failed: ${doc.name}" }
    }

    override fun readBytes(entry: FileHandle): ByteArray = context.readAllBytes(entry)

    override fun readTimestamps(entry: FileHandle): FileTimestamps {
        val modified = entry.documentFile().lastModified().takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) }
        return FileTimestamps(created = null, modified = modified)
    }

    // Params unused on purpose -- signature is the contract; see the class doc for why this is a no-op.
    @Suppress("UnusedParameter")
    override fun writeTimestamps(entry: FileHandle, timestamps: FileTimestamps) = Unit

    // The storage provider refuses a document that is gone with an IllegalArgumentException: for a caller it is a file
    // that cannot be read (#192), like any other.
    override fun readRange(entry: FileHandle, offset: Long, length: Int): ByteArray = try {
        context.contentResolver.openDescriptor(entry, "r").use { pfd ->
            FileInputStream(pfd.fileDescriptor).channel.use { channel ->
                ChannelRange.read(channel.size(), offset, length) { buffer, at -> channel.read(buffer, at) }
            }
        }
    } catch (e: IllegalArgumentException) {
        throw IOException(e.message, e)
    }

    // "rw", never "rwt": the file is not truncated. A provider that cannot seek (a cloud one) throws here, and the
    // save fails with its message.
    override fun overwriteAt(entry: FileHandle, offset: Long, bytes: ByteArray) {
        context.contentResolver.openDescriptor(entry, "rw").use { pfd ->
            FileOutputStream(pfd.fileDescriptor).channel.use { channel ->
                ChannelRange.write(channel.size(), offset, bytes) { buffer, at -> channel.write(buffer, at) }
                channel.force(true)
            }
        }
    }
}

private fun DocumentFile.toEntry(): FileEntry =
    FileEntry(AndroidFileHandle(this), name.orEmpty(), isDirectory, if (isDirectory) 0 else length())

// A provider that fails the query leaves the folder looking empty, as `DocumentFile.listFiles` does.
@Suppress("TooGenericExceptionCaught") // a provider can throw any runtime exception
private fun Context.listedEntries(folder: DocumentFile): List<FileEntry> {
    val children = try {
        folder.childDocuments(contentResolver)
    } catch (e: Exception) {
        Log.w(LOG_TAG, "cannot list ${folder.uri}", e)
        emptyList()
    }
    return children.map {
        val size = if (it.isDirectory) 0 else it.size ?: 0
        FileEntry(AndroidFileHandle.listed(this, folder, it.uri), it.name.orEmpty(), it.isDirectory, size)
    }
}

// Never `listFiles`: it reads a failed query as no children, and the storage deletes a folder with its contents. A
// folder that cannot be read is kept, as one that is not empty.
@Suppress("TooGenericExceptionCaught") // a provider can throw any runtime exception
private fun Context.mayHaveChildren(folder: DocumentFile): Boolean =
    try {
        folder.childNames(contentResolver).isNotEmpty()
    } catch (e: Exception) {
        Log.w(LOG_TAG, "cannot read ${folder.uri}", e)
        true
    }

internal fun FileHandle.documentFile(): DocumentFile = (this as AndroidFileHandle).documentFile

internal fun FileHandle.parentDocument(): DocumentFile? = (this as AndroidFileHandle).parent

internal fun ContentResolver.openDescriptor(entry: FileHandle, mode: String): ParcelFileDescriptor {
    val uri = entry.documentFile().uri
    return openFileDescriptor(uri, mode) ?: error("cannot open $uri")
}

internal fun Context.readAllBytes(entry: FileHandle): ByteArray {
    val uri = entry.documentFile().uri
    return contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("cannot open $uri")
}
