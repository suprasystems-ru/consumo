package ru.consumo.app.data.repo

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class BackupScope(val code: String, val fileNamePart: String) {
    ALL("ALL", ""),
    CATEGORIES("CATEGORIES", "-categories"),
    JOURNAL("JOURNAL", "-journal");

    companion object {
        fun fromCode(code: String?): BackupScope = entries.firstOrNull { it.code == code } ?: ALL
    }
}

data class ImportOutcome(val scope: BackupScope)

/**
 * Consistent backup export/import through SQLite's VACUUM INTO.
 * A backup file carries a scope marker (backup_meta table):
 *  - ALL: the whole database (categories + journal) is replaced on import;
 *  - CATEGORIES: the file holds categories and their closure only; import replaces
 *    categories while keeping journal entries (categories used by journal stay);
 *  - JOURNAL: the file holds the journal plus a category snapshot used to relink
 *    entries; import replaces the journal and matches/creates categories.
 * Import validates the candidate file before touching the live database.
 */
class BackupManager(private val context: Context) {

    fun databaseFile(): File = context.getDatabasePath("consumo.db")

    fun exportTo(target: Uri, scope: BackupScope = BackupScope.ALL): Result<Unit> = runCatching {
        val dbFile = databaseFile()
        check(dbFile.exists()) { "База данных ещё не создана" }
        val temp = File(context.cacheDir, "consumo-backup-" + System.currentTimeMillis() + ".db")
        temp.delete()
        try {
            snapshotDatabase(dbFile, temp)
            markScope(temp, scope)
            context.contentResolver.openOutputStream(target)?.use { out ->
                FileInputStream(temp).use { input -> input.copyTo(out) }
            } ?: error("Не удалось открыть файл для записи")
        } finally {
            temp.delete()
        }
    }

    private fun snapshotDatabase(dbFile: File, temp: File) {
        try {
            val db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY
            )
            try {
                db.execSQL("VACUUM INTO ?", arrayOf(temp.absolutePath))
            } finally {
                db.close()
            }
            if (temp.exists() && temp.length() > 0) return
        } catch (_: Throwable) {
            // SQLite builds without VACUUM INTO (older engines / test shadow) fall back to a file copy.
        }
        temp.delete()
        File(temp.absolutePath + "-wal").delete()
        File(temp.absolutePath + "-shm").delete()
        dbFile.copyTo(temp, overwrite = true)
        File(dbFile.absolutePath + "-wal").takeIf { it.exists() }
            ?.copyTo(File(temp.absolutePath + "-wal"), overwrite = true)
        File(dbFile.absolutePath + "-shm").takeIf { it.exists() }
            ?.copyTo(File(temp.absolutePath + "-shm"), overwrite = true)
    }

    private fun markScope(file: File, scope: BackupScope) {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS backup_meta (key TEXT PRIMARY KEY, value TEXT)")
            db.execSQL("DELETE FROM backup_meta")
            db.execSQL("INSERT INTO backup_meta(key, value) VALUES ('scope', ?)", arrayOf<Any?>(scope.code))
            if (scope == BackupScope.CATEGORIES) {
                db.beginTransaction()
                try {
                    db.execSQL("DELETE FROM transaction_ancestors")
                    db.execSQL("DELETE FROM transactions")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        } finally {
            db.close()
        }
    }

    fun importFrom(source: Uri): Result<ImportOutcome> = runCatching {
        val temp = File(context.cacheDir, "consumo-import-" + System.currentTimeMillis() + ".db")
        temp.delete()
        try {
            context.contentResolver.openInputStream(source)?.use { input ->
                FileOutputStream(temp).use { out -> input.copyTo(out) }
            } ?: error("Не удалось открыть файл")
            validateCandidate(temp)
            val scope = readScope(temp)
            val dbFile = databaseFile()
            dbFile.parentFile?.mkdirs()
            when (scope) {
                BackupScope.ALL -> replaceDatabase(temp, dbFile)
                BackupScope.CATEGORIES -> importCategories(temp, dbFile)
                BackupScope.JOURNAL -> importJournal(temp, dbFile)
            }
            ImportOutcome(scope)
        } finally {
            temp.delete()
        }
    }

    private fun replaceDatabase(source: File, dbFile: File) {
        copyDatabaseFile(source, dbFile)
    }

    private fun copyDatabaseFile(source: File, dbFile: File) {
        FileInputStream(source).use { input ->
            FileOutputStream(dbFile).use { out -> input.copyTo(out) }
        }
        File(dbFile.absolutePath + "-wal").delete()
        File(dbFile.absolutePath + "-shm").delete()
    }

    private fun stripMeta(file: File) {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL("DROP TABLE IF EXISTS backup_meta")
        } finally {
            db.close()
        }
    }

    private fun readScope(file: File): BackupScope {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val hasMeta = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='backup_meta'", null
            ).use { it.moveToFirst() }
            if (!hasMeta) return BackupScope.ALL
            db.rawQuery("SELECT value FROM backup_meta WHERE key='scope'", null).use { c ->
                if (c.moveToFirst()) return BackupScope.fromCode(c.getString(0))
            }
            return BackupScope.ALL
        } finally {
            db.close()
        }
    }

    private fun importCategories(backupFile: File, dbFile: File) {
        val backup = readBackup(backupFile)
        if (!dbFile.exists()) {
            copyDatabaseFile(backupFile, dbFile)
            stripMeta(dbFile)
            return
        }
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL("PRAGMA foreign_keys=ON")
            db.beginTransaction()
            try {
                val backupIds = backup.categories.map { it.id }.toSet()
                for (c in parentFirst(backup.categories)) {
                    upsertCategory(db, c)
                }
                val keep = HashSet<Long>(backupIds)
                db.rawQuery("SELECT DISTINCT category_id FROM transactions", null).use { c ->
                    while (c.moveToNext()) keep.add(c.getLong(0))
                }
                db.rawQuery("SELECT DISTINCT group_id FROM transaction_ancestors", null).use { c ->
                    while (c.moveToNext()) keep.add(c.getLong(0))
                }
                val live = readCategories(db)
                val liveById = live.associateBy { it.id }
                val queue = ArrayDeque<Long>(keep)
                while (queue.isNotEmpty()) {
                    val cur = queue.removeFirst()
                    val parentId = liveById[cur]?.parentId ?: continue
                    if (keep.add(parentId)) queue.add(parentId)
                }
                val toDelete = live.filter { it.id !in keep }
                    .sortedByDescending { depthOf(it.id, liveById) }
                for (c in toDelete) {
                    db.delete("categories", "id = ?", arrayOf(c.id.toString()))
                }
                rebuildClosure(db, readCategories(db))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            db.close()
        }
    }

    private fun importJournal(backupFile: File, dbFile: File) {
        val backup = readBackup(backupFile)
        if (!dbFile.exists()) {
            copyDatabaseFile(backupFile, dbFile)
            stripMeta(dbFile)
            return
        }
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL("PRAGMA foreign_keys=ON")
            db.beginTransaction()
            try {
                val live = readCategories(db)
                val liveById = live.associateBy { it.id }
                val backupById = backup.categories.associateBy { it.id }
                val liveByKey = HashMap<String, Long>()
                for (c in live) liveByKey.putIfAbsent(naturalKey(c, liveById), c.id)
                val mapping = HashMap<Long, Long>()
                for (c in parentFirst(backup.categories)) {
                    val key = naturalKey(c, backupById)
                    val sameId = liveById[c.id]
                    val mapped = when {
                        sameId != null && naturalKey(sameId, liveById) == key -> c.id
                        liveByKey.containsKey(key) -> liveByKey[key]!!
                        else -> {
                            val parentLive = c.parentId?.let { mapping[it] }
                            val values = ContentValues().apply {
                                put("kind", c.kind)
                                put("name", c.name)
                                put("iconKey", c.iconKey)
                                if (parentLive != null) put("parent_id", parentLive) else putNull("parent_id")
                                put("is_group", if (c.isGroup) 1 else 0)
                                put("is_archived", if (c.isArchived) 1 else 0)
                                put("usage_count", c.usageCount)
                                put("sort_order", c.sortOrder)
                                put("created_at", c.createdAt)
                            }
                            db.insertOrThrow("categories", null, values)
                        }
                    }
                    mapping[c.id] = mapped
                    liveByKey.putIfAbsent(key, mapped)
                }
                db.execSQL("DELETE FROM transaction_ancestors")
                db.execSQL("DELETE FROM transactions")
                for (tx in backup.transactions) {
                    val categoryId = mapping[tx.categoryId] ?: continue
                    db.execSQL(
                        "INSERT INTO transactions(id, kind, amount_minor, category_id, occurred_at, note, created_at, updated_at) " +
                            "VALUES (?,?,?,?,?,?,?,?)",
                        arrayOf<Any?>(
                            tx.id, tx.kind, tx.amountMinor, categoryId, tx.occurredAt,
                            tx.note, tx.createdAt, tx.updatedAt
                        )
                    )
                }
                for (a in backup.ancestors) {
                    val groupId = mapping[a.groupId] ?: continue
                    db.execSQL(
                        "INSERT OR REPLACE INTO transaction_ancestors(transaction_id, group_id, depth) VALUES (?,?,?)",
                        arrayOf<Any?>(a.transactionId, groupId, a.depth)
                    )
                }
                rebuildClosure(db, readCategories(db))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            db.close()
        }
    }

    private data class CatRow(
        val id: Long,
        val kind: String,
        val name: String,
        val iconKey: String,
        val parentId: Long?,
        val isGroup: Boolean,
        val isArchived: Boolean,
        val usageCount: Int,
        val sortOrder: Int,
        val createdAt: Long
    )

    private data class TxRow(
        val id: Long,
        val kind: String,
        val amountMinor: Long,
        val categoryId: Long,
        val occurredAt: Long,
        val note: String?,
        val createdAt: Long,
        val updatedAt: Long
    )

    private data class AncestorRow(val transactionId: Long, val groupId: Long, val depth: Int)

    private data class BackupData(
        val categories: List<CatRow>,
        val transactions: List<TxRow>,
        val ancestors: List<AncestorRow>
    )

    private fun readBackup(file: File): BackupData {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            return BackupData(readCategories(db), readTransactions(db), readAncestors(db))
        } finally {
            db.close()
        }
    }

    private fun readCategories(db: SQLiteDatabase): List<CatRow> {
        val result = ArrayList<CatRow>()
        db.rawQuery(
            "SELECT id, kind, name, iconKey, parent_id, is_group, is_archived, usage_count, sort_order, created_at FROM categories",
            null
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    CatRow(
                        id = c.getLong(0),
                        kind = c.getString(1),
                        name = c.getString(2),
                        iconKey = c.getString(3),
                        parentId = if (c.isNull(4)) null else c.getLong(4),
                        isGroup = c.getInt(5) != 0,
                        isArchived = c.getInt(6) != 0,
                        usageCount = c.getInt(7),
                        sortOrder = c.getInt(8),
                        createdAt = c.getLong(9)
                    )
                )
            }
        }
        return result
    }

    private fun readTransactions(db: SQLiteDatabase): List<TxRow> {
        val result = ArrayList<TxRow>()
        db.rawQuery(
            "SELECT id, kind, amount_minor, category_id, occurred_at, note, created_at, updated_at FROM transactions",
            null
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    TxRow(
                        id = c.getLong(0),
                        kind = c.getString(1),
                        amountMinor = c.getLong(2),
                        categoryId = c.getLong(3),
                        occurredAt = c.getLong(4),
                        note = if (c.isNull(5)) null else c.getString(5),
                        createdAt = c.getLong(6),
                        updatedAt = c.getLong(7)
                    )
                )
            }
        }
        return result
    }

    private fun readAncestors(db: SQLiteDatabase): List<AncestorRow> {
        val result = ArrayList<AncestorRow>()
        db.rawQuery("SELECT transaction_id, group_id, depth FROM transaction_ancestors", null).use { c ->
            while (c.moveToNext()) {
                result.add(AncestorRow(c.getLong(0), c.getLong(1), c.getInt(2)))
            }
        }
        return result
    }

    private fun upsertCategory(db: SQLiteDatabase, c: CatRow) {
        val updateArgs = arrayOf<Any?>(
            c.kind, c.name, c.iconKey, c.parentId,
            if (c.isGroup) 1 else 0, if (c.isArchived) 1 else 0,
            c.usageCount, c.sortOrder, c.createdAt, c.id
        )
        db.execSQL(
            "UPDATE categories SET kind=?, name=?, iconKey=?, parent_id=?, is_group=?, is_archived=?, " +
                "usage_count=?, sort_order=?, created_at=? WHERE id=?",
            updateArgs
        )
        val changed = db.rawQuery("SELECT changes()", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (changed == 0) {
            db.execSQL(
                "INSERT INTO categories(id, kind, name, iconKey, parent_id, is_group, is_archived, usage_count, sort_order, created_at) " +
                    "VALUES (?,?,?,?,?,?,?,?,?,?)",
                arrayOf<Any?>(
                    c.id, c.kind, c.name, c.iconKey, c.parentId,
                    if (c.isGroup) 1 else 0, if (c.isArchived) 1 else 0,
                    c.usageCount, c.sortOrder, c.createdAt
                )
            )
        }
    }

    private fun parentFirst(rows: List<CatRow>): List<CatRow> {
        val byId = rows.associateBy { it.id }
        val result = ArrayList<CatRow>()
        val visited = HashSet<Long>()
        fun add(row: CatRow) {
            if (!visited.add(row.id)) return
            val parentId = row.parentId
            if (parentId != null) {
                val parent = byId[parentId]
                if (parent != null) add(parent)
            }
            result.add(row)
        }
        rows.forEach { add(it) }
        return result
    }

    private fun naturalKey(c: CatRow, byId: Map<Long, CatRow>): String {
        val cache = HashMap<Long, String>()
        return naturalKey(c, byId, cache, HashSet())
    }

    private fun naturalKey(
        c: CatRow,
        byId: Map<Long, CatRow>,
        cache: MutableMap<Long, String>,
        visiting: MutableSet<Long>
    ): String {
        cache[c.id]?.let { return it }
        if (!visiting.add(c.id)) return c.kind + "|" + c.name + "|" + c.isGroup
        val parent = c.parentId?.let { byId[it] }
        val parentKey = if (parent == null) "" else naturalKey(parent, byId, cache, visiting)
        visiting.remove(c.id)
        val key = c.kind + "|" + c.name + "|" + (if (c.isGroup) "G" else "C") + "|" + parentKey
        cache[c.id] = key
        return key
    }

    private fun depthOf(id: Long, byId: Map<Long, CatRow>): Int {
        var depth = 0
        var parentId = byId[id]?.parentId
        val visited = HashSet<Long>()
        while (parentId != null && visited.add(parentId)) {
            depth++
            parentId = byId[parentId]?.parentId
        }
        return depth
    }

    private fun rebuildClosure(db: SQLiteDatabase, rows: List<CatRow>) {
        db.execSQL("DELETE FROM category_closure")
        val byId = rows.associateBy { it.id }
        for (row in rows) {
            db.execSQL(
                "INSERT OR REPLACE INTO category_closure(ancestor_id, descendant_id, depth) VALUES (?,?,0)",
                arrayOf<Any?>(row.id, row.id)
            )
            var parentId = row.parentId
            var depth = 1
            val visited = HashSet<Long>()
            while (parentId != null && visited.add(parentId)) {
                val parent = byId[parentId] ?: break
                db.execSQL(
                    "INSERT OR REPLACE INTO category_closure(ancestor_id, descendant_id, depth) VALUES (?,?,?)",
                    arrayOf<Any?>(parent.id, row.id, depth)
                )
                parentId = parent.parentId
                depth++
            }
        }
    }

    private fun validateCandidate(file: File) {
        check(file.length() > 0) { "Файл пуст" }
        val header = ByteArray(16)
        FileInputStream(file).use { it.read(header) }
        val magic = "SQLite format 3" + Character.toString(0)
        check(header.size == 16 && String(header) == magic) { "Это не файл резервной копии" }
        val db = SQLiteDatabase.openDatabase(
            file.absolutePath, null, SQLiteDatabase.OPEN_READONLY
        )
        try {
            val integrity = db.rawQuery("PRAGMA integrity_check", null).use { c ->
                if (c.moveToFirst()) c.getString(0) else "failed"
            }
            check(integrity.equals("ok", ignoreCase = true)) { "Файл повреждён" }
            val tables = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table'", null
            ).use { c ->
                val set = HashSet<String>()
                while (c.moveToNext()) set.add(c.getString(0))
                set
            }
            for (required in listOf("categories", "category_closure", "transactions", "transaction_ancestors")) {
                check(required in tables) { "В файле отсутствует таблица " + required }
            }
        } finally {
            db.close()
        }
    }
}
