package ru.consumo.app.data.repo

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Consistent backup export/import through SQLite's VACUUM INTO.
 * Import validates the candidate file before swapping the live database.
 */
class BackupManager(private val context: Context) {

    fun databaseFile(): File = context.getDatabasePath("consumo.db")

    fun exportTo(target: Uri): Result<Unit> = runCatching {
        val dbFile = databaseFile()
        check(dbFile.exists()) { "База данных ещё не создана" }
        val temp = File(context.cacheDir, "consumo-backup-" + System.currentTimeMillis() + ".db")
        temp.delete()
        try {
            val db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY
            )
            try {
                db.execSQL("VACUUM INTO ?", arrayOf(temp.absolutePath))
            } finally {
                db.close()
            }
            context.contentResolver.openOutputStream(target)?.use { out ->
                FileInputStream(temp).use { input -> input.copyTo(out) }
            } ?: error("Не удалось открыть файл для записи")
        } finally {
            temp.delete()
        }
    }

    fun importFrom(source: Uri): Result<Unit> = runCatching {
        val temp = File(context.cacheDir, "consumo-import-" + System.currentTimeMillis() + ".db")
        temp.delete()
        try {
            context.contentResolver.openInputStream(source)?.use { input ->
                FileOutputStream(temp).use { out -> input.copyTo(out) }
            } ?: error("Не удалось открыть файл")
            validateCandidate(temp)
            val dbFile = databaseFile()
            dbFile.parentFile?.mkdirs()
            FileInputStream(temp).use { input ->
                FileOutputStream(dbFile).use { out -> input.copyTo(out) }
            }
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
        } finally {
            temp.delete()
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
