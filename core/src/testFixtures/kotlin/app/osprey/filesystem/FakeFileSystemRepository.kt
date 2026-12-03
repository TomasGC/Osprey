package app.osprey.filesystem

import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant

/**
 * In-memory [FileSystemRepository], backing every `:core` planner's unit tests from here on.
 * Seeded and inspected through [addFile]/[addFolder]/[root] — those are fake-only test
 * scaffolding, not part of the interface under test.
 *
 * With [ignoreCase] two names that differ only by case are one name, as on Windows and Android's shared storage (#132).
 */
class FakeFileSystemRepository(private val ignoreCase: Boolean = false) : FileSystemRepository {

    private class Node(
        var name: String,
        var parentId: Long,
        var isDirectory: Boolean,
        var bytes: ByteArray = ByteArray(0),
        var timestamps: FileTimestamps = FileTimestamps(),
    )

    private data class Handle(val id: Long) : FileHandle

    private val nodes = mutableMapOf<Long, Node>()
    private var nextId = 1L

    /** The repository's single top-level folder; every [addFile]/[addFolder] call starts from here. */
    val root: FileHandle = Handle(0L).also { nodes[0L] = Node(name = "", parentId = -1L, isDirectory = true) }

    /** Test scaffolding: creates [name] as a file directly inside [parent]. */
    fun addFile(parent: FileHandle, name: String, bytes: ByteArray = ByteArray(0)): FileHandle =
        newNode(parent, name, isDirectory = false, bytes = bytes.copyOf())

    /** Test scaffolding: creates [name] as a subfolder directly inside [parent]. */
    fun addFolder(parent: FileHandle, name: String): FileHandle =
        newNode(parent, name, isDirectory = true)

    override fun list(folder: FileHandle): List<FileEntry> {
        val folderId = folder.id()
        if (nodes[folderId]?.isDirectory != true) return emptyList()
        return nodes.filterValues { it.parentId == folderId }
            .map { (id, node) -> node.toEntry(id) }
            .sortedBy { it.name }
    }

    override fun rename(entry: FileHandle, newName: String): FileHandle {
        val id = entry.id()
        val node = nodes.getValue(id)
        requireNoCollision(node.parentId, newName, exceptId = id)
        node.name = newName
        return entry
    }

    override fun move(entry: FileHandle, destFolder: FileHandle, newName: String?): FileHandle {
        val id = entry.id()
        val node = nodes.getValue(id)
        val destId = destFolder.id()
        val targetName = newName ?: node.name
        requireNoCollision(destId, targetName, exceptId = id)
        node.parentId = destId
        node.name = targetName
        return entry
    }

    override fun createFolder(parent: FileHandle, name: String): FileHandle {
        val parentId = parent.id()
        val existing = nodes.entries.find { it.value.parentId == parentId && it.value.name.equals(name, ignoreCase) }
        if (existing != null) {
            if (existing.value.isDirectory) return Handle(existing.key)
            throw FileAlreadyExistsException("$name already exists as a file")
        }
        return newNode(parent, name, isDirectory = true)
    }

    override fun deleteEmptyFolder(folder: FileHandle) {
        val id = folder.id()
        val hasChildren = nodes.values.any { it.parentId == id }
        if (hasChildren) throw DirectoryNotEmptyException("folder is not empty")
        nodes.remove(id)
    }

    override fun copyTo(entry: FileHandle, destFolder: FileHandle, newName: String?): FileHandle {
        val node = nodes.getValue(entry.id())
        val destId = destFolder.id()
        val targetName = newName ?: node.name
        requireNoCollision(destId, targetName, exceptId = -1L)
        return newNode(destFolder, targetName, isDirectory = false, bytes = node.bytes.copyOf())
    }

    override fun delete(entry: FileHandle) {
        nodes.remove(entry.id())
    }

    override fun contentHash(entry: FileHandle): String =
        sha256Hex(ByteArrayInputStream(nodes.getValue(entry.id()).bytes))

    override fun name(entry: FileHandle): String = nodes.getValue(entry.id()).name

    override fun size(entry: FileHandle): Long = nodes.getValue(entry.id()).bytes.size.toLong()

    override fun readBytes(entry: FileHandle): ByteArray = nodes.getValue(entry.id()).bytes.copyOf()

    override fun readTimestamps(entry: FileHandle): FileTimestamps = nodes.getValue(entry.id()).timestamps

    override fun writeTimestamps(entry: FileHandle, timestamps: FileTimestamps) {
        val node = nodes.getValue(entry.id())
        node.timestamps = FileTimestamps(
            created = timestamps.created ?: node.timestamps.created,
            modified = timestamps.modified ?: node.timestamps.modified,
        )
    }

    override fun readRange(entry: FileHandle, offset: Long, length: Int): ByteArray {
        val bytes = (nodes[entry.id()] ?: throw IOException("no such file")).bytes
        val from = offset.toInt().coerceAtMost(bytes.size)
        return bytes.copyOfRange(from, (from + length).coerceAtMost(bytes.size))
    }

    /** Like a real file system, a write in place touches the modified time. */
    override fun overwriteAt(entry: FileHandle, offset: Long, bytes: ByteArray) {
        val node = nodes.getValue(entry.id())
        if (offset + bytes.size > node.bytes.size) throw IOException("range is outside the file")
        bytes.copyInto(node.bytes, offset.toInt())
        node.timestamps = node.timestamps.copy(modified = Instant.now())
    }

    override fun replaceContent(entry: FileHandle, bytes: ByteArray) {
        val node = nodes[entry.id()] ?: throw IOException("no such file")
        node.bytes = bytes.copyOf()
        node.timestamps = node.timestamps.copy(modified = Instant.now())
    }

    private fun newNode(
        parent: FileHandle,
        name: String,
        isDirectory: Boolean,
        bytes: ByteArray = ByteArray(0),
    ): FileHandle {
        val id = nextId++
        nodes[id] = Node(name, parent.id(), isDirectory, bytes)
        return Handle(id)
    }

    private fun requireNoCollision(parentId: Long, name: String, exceptId: Long) {
        val collision = nodes.entries.any { (id, node) ->
            id != exceptId && node.parentId == parentId && node.name.equals(name, ignoreCase)
        }
        if (collision) throw FileAlreadyExistsException("$name already exists")
    }

    private fun Node.toEntry(id: Long): FileEntry = FileEntry(Handle(id), name, isDirectory, bytes.size.toLong())

    private fun FileHandle.id(): Long = (this as Handle).id
}
