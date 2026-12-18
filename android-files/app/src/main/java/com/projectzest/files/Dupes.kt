package com.projectzest.files

import java.io.File
import java.security.MessageDigest

/**
 * Duplicate finder that reads as little as possible:
 *  1. group by size (free: one directory walk, nothing is opened),
 *  2. inside a size group, hash only the first [HEAD] bytes,
 *  3. only files that still match get a full SHA-256.
 * A file of [HEAD] bytes or less is fully hashed at step 2, so it never gets a third pass.
 * Plain JVM logic (DupesTest). Used without root; the root path keeps its shell version (Analyze.duplicates).
 */
object Dupes {
    const val HEAD = 64 * 1024
    private const val MAX_GROUPS = 200

    data class Group(val size: Long, val paths: List<String>) {
        /** Bytes that would be freed by keeping one copy. */
        val wasted: Long get() = size * (paths.size - 1)
    }

    /** Paths that are never offered: Zile's own trash and the app-private Android folders (apps keep copies there on purpose). */
    fun skip(f: File): Boolean {
        val p = f.path
        return p.contains("/.ZestTrash") || Regex("(^|/)Android/(data|obb)(/|$)").containsMatchIn(p)
    }

    /** Hash of the first [n] bytes (the whole file when it is shorter). */
    fun headHash(f: File, n: Int = HEAD): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(minOf(n, 64 * 1024))
        var left = n
        f.inputStream().use { i ->
            while (left > 0) {
                val r = i.read(buf, 0, minOf(buf.size, left))
                if (r < 0) break
                md.update(buf, 0, r); left -= r
            }
        }
        return Hash.hex(md.digest())
    }

    /**
     * Walks [root] and returns groups of identical files, the ones that waste the most first.
     * [minSize] skips tiny files (empty files are all "equal" and the junk finder handles them). [stop] is polled between files.
     */
    fun scan(root: File, minSize: Long = 1, stop: () -> Boolean = { false }): List<Group> {
        val bySize = HashMap<Long, MutableList<File>>()
        root.walkTopDown()
            .onEnter { d -> !skip(d) && (d == root || !java.nio.file.Files.isSymbolicLink(d.toPath())) }   // not into skipped folders, not through symlinked folders
            .forEach { f ->
                if (stop()) return emptyList()
                if (f.isFile && !skip(f)) {
                    val len = f.length()
                    if (len >= minSize) bySize.getOrPut(len) { ArrayList() }.add(f)
                }
            }
        val groups = ArrayList<Group>()
        for ((size, sameSize) in bySize) {
            if (sameSize.size < 2) continue
            // step 2: first 64 KB
            val byHead = HashMap<String, MutableList<File>>()
            for (f in sameSize) {
                if (stop()) return emptyList()
                val h = runCatching { headHash(f) }.getOrNull() ?: continue
                byHead.getOrPut(h) { ArrayList() }.add(f)
            }
            for (sameHead in byHead.values) {
                if (sameHead.size < 2) continue
                if (size <= HEAD) { groups.add(Group(size, sameHead.map { it.path }.sorted())); continue }   // already fully hashed
                // step 3: full hash, only for what is left
                val byFull = HashMap<String, MutableList<String>>()
                for (f in sameHead) {
                    if (stop()) return emptyList()
                    val h = runCatching { Hash.sha256(f) }.getOrNull() ?: continue
                    byFull.getOrPut(h) { ArrayList() }.add(f.path)
                }
                byFull.values.filter { it.size > 1 }.forEach { groups.add(Group(size, it.sorted())) }
            }
        }
        return groups.sortedWith(compareByDescending<Group> { it.wasted }.thenBy { it.paths.first() }).take(MAX_GROUPS)
    }
}
