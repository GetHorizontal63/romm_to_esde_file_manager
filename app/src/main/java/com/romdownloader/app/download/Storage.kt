package com.romdownloader.app.download

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.romdownloader.app.data.AppSettings
import com.romdownloader.app.data.ConsoleDef
import com.romdownloader.app.data.Consoles
import com.romdownloader.app.data.DeviceIndex
import com.romdownloader.app.data.GameKeys
import com.romdownloader.app.data.Rom
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream

/** Storage Access Framework helpers. Every write goes through a user-granted folder tree. */
object Storage {

    /** Folder a console's ROMs go into. Creates the ES-DE sub-folder under the root when [create] is set. */
    fun consoleDir(ctx: Context, s: AppSettings, def: ConsoleDef, create: Boolean): DocumentFile? {
        val cfg = s.config(def.id)
        cfg.customTreeUri?.let { return DocumentFile.fromTreeUri(ctx, Uri.parse(it))?.takeIf { d -> d.exists() } }
        val root = s.rootTreeUri?.let { DocumentFile.fromTreeUri(ctx, Uri.parse(it)) } ?: return null
        if (!root.exists()) return null
        val name = cfg.effectiveFolder(def)
        return findChild(ctx, root, name, dirOnly = true) ?: if (create) root.createDirectory(name) else null
    }

    /** Human-readable location, e.g. "ROMs/psp". */
    fun describe(ctx: Context, s: AppSettings, def: ConsoleDef): String {
        val cfg = s.config(def.id)
        cfg.customTreeUri?.let { return treeLabel(Uri.parse(it)) }
        val root = s.rootTreeUri ?: return "Not set"
        return treeLabel(Uri.parse(root)) + "/" + cfg.effectiveFolder(def)
    }

    fun treeLabel(uri: Uri): String = runCatching {
        val id = DocumentsContract.getTreeDocumentId(uri) // e.g. "primary:ROMs" or "1234-ABCD:ROMs"
        val (vol, path) = id.split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val volume = if (vol == "primary") "Internal" else "SD ($vol)"
        if (path.isEmpty()) volume else "$volume/$path"
    }.getOrDefault(uri.toString())

    /** Lists child names quickly via a single provider query (DocumentFile.listFiles is much slower). */
    fun childNames(ctx: Context, dir: DocumentFile): List<Pair<String, Boolean>> {
        val treeUri = dir.uri
        val docId = runCatching { DocumentsContract.getDocumentId(treeUri) }.getOrElse { DocumentsContract.getTreeDocumentId(treeUri) }
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val out = mutableListOf<Pair<String, Boolean>>()
        runCatching {
            ctx.contentResolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    out += (c.getString(0) ?: continue) to (c.getString(1) == DocumentsContract.Document.MIME_TYPE_DIR)
                }
            }
        }
        return out
    }

    fun findChild(ctx: Context, dir: DocumentFile, name: String, dirOnly: Boolean = false): DocumentFile? {
        // findFile is case-sensitive and slow; match case-insensitively by listing once.
        val match = childNames(ctx, dir).firstOrNull { it.first.equals(name, true) && (!dirOnly || it.second) } ?: return null
        return dir.findFile(match.first)
    }

    fun createFile(ctx: Context, dir: DocumentFile, name: String): DocumentFile {
        findChild(ctx, dir, name)?.delete() // overwrite instead of producing "name (1)"
        return dir.createFile("application/octet-stream", name)
            ?: throw java.io.IOException("Couldn't create $name – check folder permission")
    }

    fun ensureDir(ctx: Context, parent: DocumentFile, name: String): DocumentFile =
        findChild(ctx, parent, name, dirOnly = true) ?: parent.createDirectory(name)
            ?: throw java.io.IOException("Couldn't create folder $name")

    fun open(ctx: Context, f: DocumentFile): OutputStream =
        ctx.contentResolver.openOutputStream(f.uri, "w") ?: throw java.io.IOException("Couldn't open ${f.name}")

    /** Scans every console folder once and indexes entries by normalised title. */
    fun buildIndex(ctx: Context, s: AppSettings): DeviceIndex {
        val byConsole = HashMap<String, Set<String>>()
        val keys = HashMap<String, MutableSet<String>>()
        for (def in Consoles.all) {
            val dir = runCatching { consoleDir(ctx, s, def, create = false) }.getOrNull() ?: continue
            val entries = childNames(ctx, dir).filterNot { it.first.endsWith(".part", true) || it.first.startsWith(".") }
            byConsole[def.id] = entries.map { it.first.lowercase() }.toSet()
            for ((name, isDir) in entries) {
                val k = GameKeys.key(name, stripExtension = !isDir)
                if (k.length >= 3) keys.getOrPut(k) { mutableSetOf() } += def.id
            }
        }
        return DeviceIndex(byConsole, keys)
    }

    fun isArchive(name: String) = name.endsWith(".zip", true) || name.endsWith(".7z", true)

    /**
     * True when [archive] will unpack to more than one file: several file entries, or a single
     * entry that is itself an archive (its contents are unknown until it's opened).
     * Reads only the archive's directory, not its data.
     */
    fun unpacksToMultipleFiles(ctx: Context, archive: DocumentFile): Boolean {
        val pfd = ctx.contentResolver.openFileDescriptor(archive.uri, "r") ?: throw java.io.IOException("Can't read archive")
        val files = pfd.use {
            FileInputStream(it.fileDescriptor).channel.use { ch ->
                if (archive.name.orEmpty().endsWith(".7z", true)) {
                    SevenZFile.builder().setSeekableByteChannel(ch).get().use { sz ->
                        sz.entries.filter { e -> !e.isDirectory }.map { e -> e.name }
                    }
                } else {
                    ZipFile.builder().setSeekableByteChannel(ch).get().use { zf ->
                        zf.entries.toList().filter { e -> !e.isDirectory }.map { e -> e.name }
                    }
                }
            }
        }
        return files.size > 1 || files.any { isArchive(it) }
    }

    /** How many archives-inside-archives deep [extract] will go; stops runaway nesting. */
    private const val MAX_NESTED_DEPTH = 4

    private class NestedArchive(val file: DocumentFile, val name: String, val parent: DocumentFile, val atRoot: Boolean)

    /**
     * Extracts a .zip or .7z that already lives in SAF storage into [dest].
     * Archives found inside are extracted in place too (recursively) and then deleted.
     * Uses random access through the file descriptor, so no temp copy is needed.
     * @return the top-level names created in [dest].
     */
    fun extract(
        ctx: Context,
        archive: DocumentFile,
        dest: DocumentFile,
        onProgress: (done: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean,
        depth: Int = 0,
    ): List<String> {
        val nested = mutableListOf<NestedArchive>()
        val pfd = ctx.contentResolver.openFileDescriptor(archive.uri, "r") ?: throw java.io.IOException("Can't read archive")
        val created = linkedSetOf<String>()
        // One listing per directory, kept up to date as we write, instead of one query per entry.
        val dirCache = HashMap<String, DocumentFile>()
        val listing = HashMap<String, MutableSet<String>>()
        fun namesIn(key: String, d: DocumentFile) =
            listing.getOrPut(key) { childNames(ctx, d).map { it.first.lowercase() }.toMutableSet() }
        fun dirFor(path: List<String>): DocumentFile {
            var cur = dest
            var key = ""
            for (seg in path) {
                val parentKey = key
                val parent = cur
                key += "/$seg"
                cur = dirCache.getOrPut(key) {
                    val existing = if (seg.lowercase() in namesIn(parentKey, parent)) findChild(ctx, parent, seg, dirOnly = true) else null
                    (existing ?: parent.createDirectory(seg) ?: throw java.io.IOException("Couldn't create folder $seg")).also {
                        namesIn(parentKey, parent) += seg.lowercase()
                        if (existing == null) listing[key] = mutableSetOf()
                    }
                }
            }
            return cur
        }
        fun write(entryName: String, isDir: Boolean, stream: () -> InputStream, written: (Long) -> Unit) {
            val parts = entryName.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
            if (parts.isEmpty()) return
            created += parts.first()
            if (isDir) { dirFor(parts); return }
            val parentPath = parts.dropLast(1)
            val parent = dirFor(parentPath)
            val key = parentPath.joinToString("") { "/$it" }
            val fileName = parts.last()
            val names = namesIn(key, parent)
            if (fileName.lowercase() in names) findChild(ctx, parent, fileName)?.delete()
            val out = parent.createFile("application/octet-stream", fileName)
                ?: throw java.io.IOException("Couldn't create $fileName")
            names += fileName.lowercase()
            open(ctx, out).use { os -> stream().use { copy(it, os, isCancelled, written) } }
            if (isArchive(fileName)) {
                nested.removeAll { it.parent.uri == parent.uri && it.name.equals(fileName, true) }
                nested += NestedArchive(out, fileName, parent, parentPath.isEmpty())
            }
        }

        pfd.use {
            FileInputStream(it.fileDescriptor).channel.use { ch ->
                var done = 0L
                if (archive.name.orEmpty().endsWith(".7z", true)) {
                    SevenZFile.builder().setSeekableByteChannel(ch).get().use { sz ->
                        val total = sz.entries.sumOf { e -> if (e.hasStream()) e.size else 0L }
                        var e = sz.nextEntry
                        while (e != null) {
                            if (isCancelled()) throw InterruptedException()
                            val entry = e
                            write(entry.name, entry.isDirectory, { sz.getInputStream(entry) }) { n -> done += n; onProgress(done, total) }
                            e = sz.nextEntry
                        }
                    }
                } else {
                    ZipFile.builder().setSeekableByteChannel(ch).get().use { zf ->
                        val entries = zf.entries.toList()
                        val total = entries.sumOf { e -> e.size.coerceAtLeast(0) }
                        for (entry in entries) {
                            if (isCancelled()) throw InterruptedException()
                            write(entry.name, entry.isDirectory, { zf.getInputStream(entry) }) { n -> done += n; onProgress(done, total) }
                        }
                    }
                }
            }
        }
        // Archives inside the archive (e.g. a multi-file bundle of per-disc zips): open those too.
        if (depth < MAX_NESTED_DEPTH) {
            for (n in nested) {
                if (isCancelled()) throw InterruptedException()
                val inner = extract(ctx, n.file, n.parent, onProgress, isCancelled, depth + 1)
                n.file.delete()
                if (n.atRoot) {
                    created.removeAll { it.equals(n.name, true) }
                    created += inner
                }
            }
        }
        return created.toList()
    }

    fun copy(input: InputStream, out: OutputStream, isCancelled: () -> Boolean, written: (Long) -> Unit) {
        val buf = ByteArray(256 * 1024)
        while (true) {
            if (isCancelled()) throw InterruptedException()
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            written(n.toLong())
        }
    }
}

/** What the app put on disk for each ROM, so "installed" checks and deletes are exact. */
@Serializable
data class InstalledEntry(val consoleId: String, val dirUri: String, val names: List<String>)

class InstalledStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("installed", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = MapSerializer(String.serializer(), InstalledEntry.serializer())

    @Synchronized fun all(): Map<String, InstalledEntry> =
        prefs.getString("map", null)?.let { runCatching { json.decodeFromString(ser, it) }.getOrNull() } ?: emptyMap()

    @Synchronized fun put(romId: Int, e: InstalledEntry) {
        prefs.edit().putString("map", json.encodeToString(ser, all() + (romId.toString() to e))).apply()
    }

    @Synchronized fun remove(romId: Int) {
        prefs.edit().putString("map", json.encodeToString(ser, all() - romId.toString())).apply()
    }

    fun get(romId: Int) = all()[romId.toString()]

    /** True when files for this ROM appear in the folder listing (by manifest, else by filename). */
    fun isInstalled(rom: Rom, names: Set<String>): Boolean {
        get(rom.id)?.let { e -> if (e.names.any { it.lowercase() in names }) return true }
        val fs = rom.fsName.lowercase()
        val stem = rom.fsNameNoExt.lowercase()
        return fs in names || stem in names || names.any { it.substringBeforeLast('.') == stem }
    }
}
