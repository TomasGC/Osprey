package app.osprey.viewer

import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository

/**
 * The whole content of [entry], or null when [copies] times its size is more than [freeMemory]: asked before the file
 * is read, because running out of memory ends the app on Android.
 */
internal fun FileSystemRepository.readIfItFits(entry: FileHandle, freeMemory: () -> Long, copies: Int): ByteArray? =
    if (freeMemory() < size(entry) * copies) null else readBytes(entry)
