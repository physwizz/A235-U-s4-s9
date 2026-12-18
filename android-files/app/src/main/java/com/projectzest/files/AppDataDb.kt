package com.projectzest.files

import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * One app database opened from a COPY in our cache (the original is never opened while the app may use it).
 * Edits go to the copy; [writeBack] stops the app, keeps a backup and puts the copy in place.
 */
class DbSession private constructor(val pkg: String, val name: String, private val dir: File, private val db: SQLiteDatabase) {
    var dirty = false
        private set

    class Page(val columns: List<String>, val rows: List<List<String>>, val rowids: List<Long>?, val raw: List<List<Any?>>)

    fun tables(): List<String> {
        val out = ArrayList<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type IN ('table','view') AND name NOT LIKE 'sqlite_%' ORDER BY name", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun schema(table: String): String =
        db.rawQuery("SELECT sql FROM sqlite_master WHERE name = ?", arrayOf(table)).use { if (it.moveToFirst()) it.getString(0) ?: "" else "" }

    fun page(table: String, offset: Int, limit: Int = 100): Page {
        val withRowid = isTable(table)
        val c = try {
            db.rawQuery(AppData.pageSql(table, limit, offset, withRowid), null)
        } catch (e: Exception) {
            return page2(table, offset, limit, false)
        }
        return read(c, withRowid)
    }

    private fun page2(table: String, offset: Int, limit: Int, withRowid: Boolean) = read(db.rawQuery(AppData.pageSql(table, limit, offset, withRowid), null), withRowid)

    private fun isTable(t: String) =
        db.rawQuery("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(t)).use { it.moveToFirst() }

    private fun read(c: android.database.Cursor, withRowid: Boolean): Page = c.use {
        val start = if (withRowid) 1 else 0
        val cols = (start until it.columnCount).map { i -> it.getColumnName(i) }
        val rows = ArrayList<List<String>>()
        val raw = ArrayList<List<Any?>>()
        val ids = ArrayList<Long>()
        while (it.moveToNext()) {
            val vals = (start until it.columnCount).map { i ->
                when (it.getType(i)) {
                    android.database.Cursor.FIELD_TYPE_NULL -> null
                    android.database.Cursor.FIELD_TYPE_INTEGER -> it.getLong(i)
                    android.database.Cursor.FIELD_TYPE_FLOAT -> it.getDouble(i)
                    android.database.Cursor.FIELD_TYPE_BLOB -> it.getBlob(i)
                    else -> it.getString(i)
                }
            }
            raw.add(vals)
            rows.add(vals.map { v -> AppData.show(v).take(300) })
            if (withRowid) ids.add(it.getLong(0))
        }
        Page(cols, rows, if (withRowid) ids else null, raw)
    }

    /** Changes one cell in the copy. Returns null when done, or the error. */
    fun update(table: String, column: String, rowid: Long, input: String, current: Any?, setNull: Boolean): String? = try {
        if (current is ByteArray) throw IllegalStateException(tr("Blob cells are read-only", "خلايا blob للقراءة بس"))
        db.execSQL(AppData.updateSql(table, column), arrayOf<Any?>(if (setNull) null else AppData.parseValue(input, current), rowid))
        dirty = true
        null
    } catch (e: Exception) { e.message ?: "error" }

    fun close() { runCatching { db.close() }; runCatching { dir.deleteRecursively() } }

    /** Puts the edited copy back. Folds the WAL into the file first so the single file is complete. */
    fun writeBack(base: String, root: Boolean): String? {
        if (!root) return tr("Needs root mode", "محتاج وضع الروت")
        return try {
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            val f = File(db.path)
            val r = Shell.run(AppData.writeBackScript(pkg, name, f.absolutePath, AppData.backupPath(base, pkg, name, stamp())), true)
            if (r.out.contains(AppData.WRITE_OK)) { dirty = false; null } else r.err.ifBlank { tr("Could not write the database back", "مقدرتش أرجّع القاعدة") }.trim()
        } catch (e: Exception) { e.message ?: "error" }
    }

    companion object {
        /** Copies the database (and its -wal / -shm) with root, checks the header, opens the copy. */
        fun open(cacheDir: File, pkg: String, name: String): Result<DbSession> {
            if (!AppData.validPkg(pkg) || !AppData.validFile(name)) return Result.failure(IllegalArgumentException("name"))
            val dir = File(cacheDir, "appdb_${System.nanoTime()}").also { it.mkdirs() }
            val src = "${AppData.ROOT}/$pkg/databases/$name"
            val dst = File(dir, name)
            val cmd = "cp -f ${Shell.q(src)} ${Shell.q(dst.path)} && " +
                "{ [ ! -f ${Shell.q("$src-wal")} ] || cp -f ${Shell.q("$src-wal")} ${Shell.q(dst.path + "-wal")}; } && " +
                "{ [ ! -f ${Shell.q("$src-shm")} ] || cp -f ${Shell.q("$src-shm")} ${Shell.q(dst.path + "-shm")}; } ; chmod 666 ${Shell.q(dst.path)} ${Shell.q(dst.path + "-wal")} ${Shell.q(dst.path + "-shm")} 2>/dev/null; [ -f ${Shell.q(dst.path)} ]"
            val r = Shell.run(cmd, true)
            val head = if (dst.exists()) dst.inputStream().use { s -> ByteArray(16).also { s.read(it) } } else ByteArray(0)
            if (!r.ok || !AppData.isSqliteHeader(head)) { dir.deleteRecursively(); return Result.failure(IllegalStateException(tr("Not a readable SQLite database (encrypted or not SQLite)", "مش قاعدة SQLite مقروءة (مشفّرة أو مش SQLite)"))) }
            return try {
                Result.success(DbSession(pkg, name, dir, SQLiteDatabase.openDatabase(dst.path, null, SQLiteDatabase.OPEN_READWRITE)))
            } catch (e: Exception) { dir.deleteRecursively(); Result.failure(e) }
        }
    }
}
