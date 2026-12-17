package com.kejipad.app.storage

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.util.UUID

internal const val LIBRARY_TRASH_FOLDER = ".kejipad-file-trash-v1"

internal enum class LibraryTrashStatus { MOVED, RESTORED, PROTECTED, OUTSIDE, MISSING, CONFLICT, FAILED }
internal data class LibraryTrashResult(val name: String, val status: LibraryTrashStatus)
internal data class LibraryTrashEntry(val id: String, val original: String, val movedAt: Long, val bytes: Long) {
    val name get() = original.substringAfterLast('/')
}
internal data class LibraryTrashContents(val items: List<LibraryTrashEntry>, val unreadable: Int)

internal class LibraryFileTrash(libraryRoot: File, private val preferHardLink: Boolean = true) {
    private val lexicalRoot = libraryRoot.absoluteFile.toPath().normalize()
    private val root = libraryRoot.canonicalFile.toPath()
    private val trash = root.resolve(LIBRARY_TRASH_FOLDER)

    fun move(
        files: List<File>, protected: Set<File> = emptySet(), blocked: () -> Boolean = { false }
    ): List<LibraryTrashResult> {
        if (files.size > LIBRARY_BATCH_LIMIT) return files.map { LibraryTrashResult(it.name, LibraryTrashStatus.FAILED) }
        return files.distinctBy { it.absolutePath }.map { source ->
            val status = try {
                val raw = source.absoluteFile.toPath()
                if (raw != raw.normalize() || !raw.startsWith(lexicalRoot))
                    throw InvalidPath()
                val relative = lexicalRoot.relativize(raw).joinToString("/")
                val origin = resolveOriginal(relative)
                if (!Files.isRegularFile(origin, NOFOLLOW_LINKS)) LibraryTrashStatus.MISSING
                else if (blocked() || origin.toFile() in protected) LibraryTrashStatus.PROTECTED
                else {
                    ensureDirectory(trash)
                    val id = UUID.randomUUID().toString()
                    val folder = Files.createDirectory(trash.resolve(id))
                    val record = folder.resolve("entry")
                    val payload = folder.resolve("payload")
                    try {
                        val length = Files.size(origin)
                        FileOutputStream(record.toFile()).use { stream ->
                            DataOutputStream(stream).use { metadata ->
                                metadata.writeInt(1)
                                metadata.writeUTF(relative)
                                metadata.writeLong(System.currentTimeMillis())
                                metadata.writeLong(length)
                                metadata.flush()
                                stream.fd.sync()
                            }
                        }
                        if (blocked() || origin.toFile() in protected) LibraryTrashStatus.PROTECTED
                        else {
                            // A unique, private destination; no cross-volume copy fallback.
                            require(resolveOriginal(relative) == origin && Files.isRegularFile(origin, NOFOLLOW_LINKS))
                            Files.move(origin, payload, ATOMIC_MOVE)
                            LibraryTrashStatus.MOVED
                        }
                    } finally {
                        // An interrupted move with a payload is always recoverable via its metadata.
                        if (!Files.exists(payload, NOFOLLOW_LINKS)) cleanup(folder)
                    }
                }
            } catch (_: InvalidPath) {
                LibraryTrashStatus.OUTSIDE
            } catch (_: Exception) {
                LibraryTrashStatus.FAILED
            }
            LibraryTrashResult(source.name, status)
        }
    }

    fun contents(): LibraryTrashContents {
        if (!Files.exists(trash, NOFOLLOW_LINKS)) return LibraryTrashContents(emptyList(), 0)
        if (!Files.isDirectory(trash, NOFOLLOW_LINKS)) return LibraryTrashContents(emptyList(), 1)
        var unreadable = 0
        val items = mutableListOf<LibraryTrashEntry>()
        Files.newDirectoryStream(trash).use { folders ->
            folders.forEach { folder ->
                if (!isId(folder.fileName.toString()) || !Files.isDirectory(folder, NOFOLLOW_LINKS)) {
                    unreadable++
                    return@forEach
                }
                // A completed restore or interrupted move before relocation has no payload.
                if (!Files.exists(folder.resolve("payload"), NOFOLLOW_LINKS)) return@forEach
                val item = readEntry(folder)
                if (item == null) unreadable++ else items += item
            }
        }
        return LibraryTrashContents(items.sortedByDescending { it.movedAt }, unreadable)
    }

    fun restore(id: String, protected: Set<File> = emptySet(), blocked: () -> Boolean = { false }): LibraryTrashResult {
        var name = "文件"
        val status = try {
            if (!isId(id) || !Files.isDirectory(trash, NOFOLLOW_LINKS)) throw InvalidPath()
            val folder = trash.resolve(id)
            val entry = readEntry(folder)
            if (entry == null) LibraryTrashStatus.MISSING
            else {
                name = entry.name
                val target = resolveOriginal(entry.original)
                when {
                    Files.exists(target, NOFOLLOW_LINKS) -> LibraryTrashStatus.CONFLICT
                    blocked() || target.toFile() in protected -> LibraryTrashStatus.PROTECTED
                    else -> {
                        // Re-create only the verified original term/course folders, never a linked directory.
                        ensureDirectory(target.parent.parent)
                        ensureDirectory(target.parent)
                        require(resolveOriginal(entry.original) == target)
                        val payload = folder.resolve("payload")
                        try {
                            restorePayload(payload, target, entry.bytes)
                        } catch (_: java.nio.file.FileAlreadyExistsException) {
                            return LibraryTrashResult(name, LibraryTrashStatus.CONFLICT)
                        }
                        // If cleanup fails, the existing verified copy is still safe and trash is retained.
                        runCatching { Files.delete(payload) }.onSuccess { cleanup(folder) }
                        LibraryTrashStatus.RESTORED
                    }
                }
            }
        } catch (_: InvalidPath) {
            LibraryTrashStatus.OUTSIDE
        } catch (_: Exception) {
            LibraryTrashStatus.FAILED
        }
        return LibraryTrashResult(name, status)
    }

    private fun restorePayload(payload: Path, target: Path, expectedBytes: Long) {
        if (preferHardLink) {
            try {
                // Atomically publishes a complete copy, or fails if anybody created the target.
                Files.createLink(target, payload)
                if (!Files.isSameFile(target, payload)) throw java.io.IOException()
                return
            } catch (exists: java.nio.file.FileAlreadyExistsException) {
                throw exists
            } catch (_: UnsupportedOperationException) {
                // Android's emulated external storage commonly does not allow hard links.
            } catch (error: java.io.IOException) {
                if (Files.exists(target, NOFOLLOW_LINKS)) throw error
            }
        }
        // CREATE_NEW never opens an existing destination. Keep the full trash payload through verification.
        var owner: Any? = null
        val expected = java.security.MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        try {
            java.nio.channels.FileChannel.open(target, java.nio.file.StandardOpenOption.CREATE_NEW,
                java.nio.file.StandardOpenOption.WRITE, NOFOLLOW_LINKS).use { out ->
                owner = fileIdentity(target)
                val sink = java.nio.channels.Channels.newOutputStream(out)
                var copied = 0L
                Files.newInputStream(payload, NOFOLLOW_LINKS).use { source ->
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        if (count > expectedBytes - copied) throw java.io.IOException()
                        sink.write(buffer, 0, count)
                        expected.update(buffer, 0, count)
                        copied += count
                    }
                }
                if (copied != expectedBytes) throw java.io.IOException()
                sink.flush()
                out.force(true)
            }
            if (!Files.isRegularFile(target, NOFOLLOW_LINKS) || Files.size(target) != expectedBytes ||
                (owner != null && fileIdentity(target) != owner)) throw java.io.IOException()
            val actual = java.security.MessageDigest.getInstance("SHA-256")
            Files.newInputStream(target, NOFOLLOW_LINKS).use { exported ->
                while (true) {
                    val read = exported.read(buffer)
                    if (read < 0) break
                    actual.update(buffer, 0, read)
                }
            }
            if (!expected.digest().contentEquals(actual.digest()) ||
                (owner != null && fileIdentity(target) != owner)) throw java.io.IOException()
        } catch (error: Exception) {
            // On a provider without a usable file identity, leave a partial destination rather than risk deleting a replacement.
            if (owner != null) runCatching {
                if (fileIdentity(target) == owner) Files.deleteIfExists(target)
            }
            throw error
        }
    }

    private fun fileIdentity(path: Path): Any? = Files.readAttributes(
        path, java.nio.file.attribute.BasicFileAttributes::class.java, NOFOLLOW_LINKS
    ).fileKey()

    private fun readEntry(folder: Path): LibraryTrashEntry? = runCatching {
        require(Files.isDirectory(folder, NOFOLLOW_LINKS))
        val payload = folder.resolve("payload")
        val record = folder.resolve("entry")
        require(Files.isRegularFile(payload, NOFOLLOW_LINKS) && Files.isRegularFile(record, NOFOLLOW_LINKS))
        require(Files.size(record) <= 4096)
        DataInputStream(Files.newInputStream(record, NOFOLLOW_LINKS)).use { metadata ->
            require(metadata.readInt() == 1)
            val original = metadata.readUTF()
            parseRelative(original)
            val timestamp = metadata.readLong()
            val bytes = metadata.readLong()
            require(bytes >= 0 && Files.size(payload) == bytes && metadata.read() == -1)
            LibraryTrashEntry(folder.fileName.toString(), original, timestamp, bytes)
        }
    }.getOrNull()

    private fun parseRelative(relative: String): List<String> = relative.split('/').also { parts ->
        if (parts.size != 3 || parts.first() == LIBRARY_TRASH_FOLDER || parts.any { part ->
                part.isBlank() || part == "." || part == ".." || part.any { it == '\\' || it == ':' || it.isISOControl() }
            }) throw InvalidPath()
    }

    private fun resolveOriginal(relative: String): Path {
        var current = root
        val parts = parseRelative(relative)
        for ((index, part) in parts.withIndex()) {
            current = current.resolve(part)
            if (!current.startsWith(root) || Files.isSymbolicLink(current)) throw InvalidPath()
            if (index < 2 && Files.exists(current, NOFOLLOW_LINKS) && !Files.isDirectory(current, NOFOLLOW_LINKS))
                throw InvalidPath()
        }
        return current
    }

    private fun ensureDirectory(path: Path) {
        if (!Files.exists(path, NOFOLLOW_LINKS)) Files.createDirectory(path)
        if (!Files.isDirectory(path, NOFOLLOW_LINKS)) throw InvalidPath()
    }

    private fun cleanup(folder: Path) {
        runCatching { Files.deleteIfExists(folder.resolve("entry")); Files.deleteIfExists(folder) }
    }

    private fun isId(id: String) = runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)

    private class InvalidPath : Exception()
}
