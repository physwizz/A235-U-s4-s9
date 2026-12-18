package com.projectzest.files

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.FileObserver
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure parts of the file-name index (plain JVM, NameIndexTest): the walk that produces the rows and the search text -> SQL.
 */
object NameWalk {
    data class Row(val path: String, val dir: String, val name: String, val size: Long, val mtime: Long, val isDir: Boolean)

    fun row(f: File): Row = Row(f.path, f.parent ?: "/", f.name, if (f.isFile) f.length() else 0L, f.lastModified(), f.isDirectory)

    /** Everything below [root] (not [root] itself). Skips Zile's trash, Android/data + Android/obb and symlinked folders (no loops). */
    fun walk(root: File): Sequence<Row> = root.walkTopDown()
        .onEnter { d -> !Dupes.skip(d) && (d == root || !java.nio.file.Files.isSymbolicLink(d.toPath())) }
        .filter { it != root && !Dupes.skip(it) }
        .map { row(it) }

    /** Case-insensitive match on every word, in any order ("holiday jpg" finds IMG_holiday.JPG). */
    fun words(q: String): List<String> = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    fun escapeLike(s: String): String = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /** WHERE clause and its arguments; [under] limits the hits to that folder and everything below it. */
    fun where(words: List<String>, under: String?): Pair<String, Array<String>> {
        val parts = ArrayList<String>()
        val args = ArrayList<String>()
        for (w in words) { parts.add("lname LIKE ? ESCAPE '\\'"); args.add("%" + escapeLike(w) + "%") }
        if (!under.isNullOrEmpty() && under != "/") { parts.add("path LIKE ? ESCAPE '\\'"); args.add(escapeLike(under.trimEnd('/')) + "/%") }
        return (if (parts.isEmpty()) "1" else parts.joinToString(" AND ")) to args.toTypedArray()
    }
}

/**
 * Names of all files under shared storage in a small SQLite table, so "find by name" is one query instead of a walk
 * (see NameIndexSync for how it is kept up to date). Content search is not indexed: that stays a grep.
 */
class NameIndex private constructor(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "names.db", null, 1) {
    data class Hit(val path: String, val name: String, val size: Long, val mtime: Long, val isDir: Boolean)

    override fun onConfigure(db: SQLiteDatabase) { db.enableWriteAheadLogging() }   // searching works while a rebuild is running

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE f(path TEXT PRIMARY KEY, dir TEXT NOT NULL, name TEXT NOT NULL, lname TEXT NOT NULL, size INTEGER NOT NULL, mtime INTEGER NOT NULL, is_dir INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX f_dir ON f(dir)")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) { db.execSQL("DROP TABLE IF EXISTS f"); onCreate(db) }

    private fun values(r: NameWalk.Row) = ContentValues(7).apply {
        put("path", r.path); put("dir", r.dir); put("name", r.name); put("lname", r.name.lowercase())
        put("size", r.size); put("mtime", r.mtime); put("is_dir", if (r.isDir) 1 else 0)
    }

    /** Replaces the whole index with a fresh walk of [root]. Returns the number of rows, or -1 when [stop] cancelled it (the old index stays). */
    fun rebuild(root: File, stop: () -> Boolean = { false }): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            db.delete("f", null, null)
            for (r in NameWalk.walk(root)) {
                if (stop()) return -1
                db.insertWithOnConflict("f", null, values(r), SQLiteDatabase.CONFLICT_REPLACE)
                n++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return n
    }

    /** Re-reads one folder (not its sub-folders): used when a file appears, goes away or is renamed there. */
    fun refreshDir(dir: File) {
        val db = writableDatabase
        val now = dir.listFiles()?.map { NameWalk.row(it) }?.filter { !Dupes.skip(File(it.path)) } ?: emptyList()
        val keep = now.map { it.path }.toHashSet()
        db.beginTransaction()
        try {
            // rows of this folder that are gone; a vanished folder takes everything below it along
            db.rawQuery("SELECT path, is_dir FROM f WHERE dir = ?", arrayOf(dir.path)).use { c ->
                while (c.moveToNext()) {
                    val p = c.getString(0)
                    if (p in keep) continue
                    db.delete("f", "path = ?", arrayOf(p))
                    if (c.getInt(1) == 1) db.delete("f", "path LIKE ? ESCAPE '\\'", arrayOf(NameWalk.escapeLike(p) + "/%"))
                }
            }
            for (r in now) db.insertWithOnConflict("f", null, values(r), SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun search(text: String, under: String?, limit: Int = 300): List<Hit> {
        val words = NameWalk.words(text)
        if (words.isEmpty()) return emptyList()
        val (where, args) = NameWalk.where(words, under)
        val out = ArrayList<Hit>()
        readableDatabase.rawQuery(
            "SELECT path, name, size, mtime, is_dir FROM f WHERE $where ORDER BY is_dir DESC, length(name), lname LIMIT $limit", args,
        ).use { c -> while (c.moveToNext()) out.add(Hit(c.getString(0), c.getString(1), c.getLong(2), c.getLong(3), c.getInt(4) == 1)) }
        return out
    }

    fun count(): Long = readableDatabase.rawQuery("SELECT COUNT(*) FROM f", null).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    companion object {
        @Volatile private var inst: NameIndex? = null
        fun get(ctx: Context): NameIndex = inst ?: synchronized(this) { inst ?: NameIndex(ctx).also { inst = it } }
    }
}

/** Keeps the index fresh: a full rebuild when it is empty or old, and a FileObserver on the folder that is on screen. */
object NameIndexSync {
    private const val PREFS = "state"
    private const val K_AT = "nameIndexAt"
    private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L
    private const val MASK = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or FileObserver.MOVED_TO or
        FileObserver.CLOSE_WRITE or FileObserver.DELETE_SELF

    private val building = AtomicBoolean(false)
    val isBuilding: Boolean get() = building.get()

    private val pool = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "zile-name-index").apply { isDaemon = true } }
    private var pending: ScheduledFuture<*>? = null
    private var observer: FileObserver? = null
    private var watched: String? = null

    /** Rebuilds when the index is empty or older than six hours. Blocks: call it from a background thread. */
    fun ensureFresh(ctx: Context, root: String, force: Boolean = false) {
        val idx = NameIndex.get(ctx)
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val age = System.currentTimeMillis() - p.getLong(K_AT, 0L)
        if (!force && age < MAX_AGE_MS && idx.count() > 0) return
        if (!building.compareAndSet(false, true)) return
        try {
            val n = idx.rebuild(File(root))
            // nothing found usually means the storage permission is not granted yet: try again next time
            if (n > 0) p.edit().putLong(K_AT, System.currentTimeMillis()).apply()
        } finally { building.set(false) }
    }

    @Synchronized
    @Suppress("DEPRECATION")   // the File constructor of FileObserver needs API 29, minSdk is 23
    fun watch(ctx: Context, dir: String) {
        if (dir == watched) return
        observer?.stopWatching()
        watched = dir
        if (!File(dir).isDirectory) { observer = null; return }
        val app = ctx.applicationContext
        observer = object : FileObserver(dir, MASK) {
            override fun onEvent(event: Int, path: String?) { schedule(app, dir) }
        }.also { it.startWatching() }
    }

    /** Many events come in bursts (a copy of 100 files): one refresh a moment after the last one. */
    @Synchronized
    private fun schedule(app: Context, dir: String) {
        pending?.cancel(false)
        pending = pool.schedule({ runCatching { NameIndex.get(app).refreshDir(File(dir)) } }, 600, TimeUnit.MILLISECONDS)
    }

    /** After Zile's own operations (paste, delete, rename) the observer may be on another folder: refresh this one directly. */
    fun touched(ctx: Context, dir: String) = schedule(ctx.applicationContext, dir)
}
