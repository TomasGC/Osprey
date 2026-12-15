package app.osprey.actions.reorg

import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.filesystem.failureReason

/**
 * Which file contents are already known, found by size first and hashed only when a size matches,
 * so a library of large videos is not read in full on every scan. A file whose content cannot be read is never a
 * match and is kept in [unhashable] (#195).
 */
internal class ContentIndex(private val fs: FileSystemRepository) {

    private val bySize = mutableMapOf<Long, MutableList<FileHandle>>()
    private val hashes = mutableMapOf<FileHandle, String>()

    private val failed = linkedSetOf<FileHandle>()

    /** The files whose content could not be read when it was needed, in the order they failed. */
    val unhashable: Set<FileHandle> get() = failed

    fun add(entry: FileEntry) {
        bySize.getOrPut(entry.sizeBytes) { mutableListOf() } += entry.handle
    }

    /**
     * The first known file with the same size and the same content as [entry], or null; also null when [entry]'s own
     * content cannot be read, which [unhashable] then says.
     */
    fun firstMatch(entry: FileEntry): FileHandle? {
        val candidates = bySize[entry.sizeBytes] ?: return null
        val hash = hashOf(entry.handle) ?: return null
        return candidates.firstOrNull { hashOf(it) == hash }
    }

    private fun hashOf(handle: FileHandle): String? {
        if (handle in failed) return null
        hashes[handle]?.let { return it }
        var hash: String? = null
        if (failureReason { hash = fs.contentHash(handle) } != null) failed += handle
        hash?.let { hashes[handle] = it }
        return hash
    }
}
