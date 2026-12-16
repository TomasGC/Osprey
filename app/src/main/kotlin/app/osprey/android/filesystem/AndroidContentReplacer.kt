package app.osprey.android.filesystem

import android.content.ContentResolver
import android.content.Context
import app.osprey.filesystem.BackedUpReplace
import app.osprey.filesystem.ChannelRange
import app.osprey.filesystem.ContentReplacer
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileTransfer
import java.io.FileOutputStream

/**
 * Replaces a whole document over SAF (#70). SAF cannot swap a file in, so the document is rewritten in place after a
 * verified copy of it has been made beside it; [BackedUpReplace] keeps the copy until the new content is read back and
 * puts the original back if it is not, so the handle stays valid and a failed write never leaves a truncated photo.
 */
class AndroidContentReplacer(
    private val context: Context,
    private val transfer: FileTransfer = AndroidFileTransfer(context),
    private val write: (ContentResolver, FileHandle, ByteArray) -> Unit = ::truncateAndWrite,
) : ContentReplacer {

    override fun replaceContent(entry: FileHandle, bytes: ByteArray) {
        val doc = entry.documentFile()
        val folder = entry.parentDocument() ?: error("cannot replace ${doc.name}: no parent")
        BackedUpReplace(transfer, ::restore)
            .replace(entry, AndroidFileHandle(folder), doc.name.orEmpty(), bytes) { target, content ->
                write(context.contentResolver, target, content)
            }
    }

    // The copy is opened first: a file is never truncated for a copy that cannot be read.
    private fun restore(backup: FileHandle, target: FileHandle) {
        val uri = backup.documentFile().uri
        val opened = goneAsIOException { context.contentResolver.openInputStream(uri) } ?: error("cannot open $uri")
        opened.use { input ->
            context.contentResolver.openDescriptor(target, "rwt").use { pfd ->
                FileOutputStream(pfd.fileDescriptor).use { output ->
                    input.copyTo(output)
                    output.channel.force(true)
                }
            }
        }
    }
}

// "rwt" truncates before it writes: the one unsafe write here, which BackedUpReplace is what makes safe.
private fun truncateAndWrite(resolver: ContentResolver, entry: FileHandle, bytes: ByteArray) {
    resolver.openDescriptor(entry, "rwt").use { pfd ->
        FileOutputStream(pfd.fileDescriptor).channel.use { channel ->
            ChannelRange.writeAll(bytes) { buffer, at -> channel.write(buffer, at) }
            channel.force(true)
        }
    }
}
