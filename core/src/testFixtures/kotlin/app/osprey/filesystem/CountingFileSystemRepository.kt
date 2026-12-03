package app.osprey.filesystem

/** Counts the folder reads and folder creations that go to [inner]. */
class CountingFileSystemRepository(private val inner: FileSystemRepository) : FileSystemRepository by inner {
    var lists = 0
        private set
    var folderCreations = 0
        private set

    override fun list(folder: FileHandle): List<FileEntry> = inner.list(folder).also { lists++ }

    override fun createFolder(parent: FileHandle, name: String): FileHandle =
        inner.createFolder(parent, name).also { folderCreations++ }
}
