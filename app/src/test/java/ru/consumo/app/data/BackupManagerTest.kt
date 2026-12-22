package ru.consumo.app.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.consumo.app.data.db.AppDatabase
import ru.consumo.app.data.repo.BackupManager
import ru.consumo.app.data.repo.BackupScope
import ru.consumo.app.data.repo.LedgerRepository
import ru.consumo.app.domain.model.TransactionKind
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BackupManagerTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: LedgerRepository
    private lateinit var manager: BackupManager

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        AppDatabase.resetInstance()
        val dbf = context.getDatabasePath("consumo.db")
        dbf.delete()
        File(dbf.absolutePath + "-wal").delete()
        File(dbf.absolutePath + "-shm").delete()
        db = AppDatabase.get(context)
        repo = LedgerRepository(db)
        repo.seedIfEmpty()
        manager = BackupManager(context)
    }

    @After fun tearDown() {
        AppDatabase.resetInstance()
    }

    private fun backupFile(name: String): File = File(context.cacheDir, name)

    private fun export(scope: BackupScope, name: String): File {
        val file = backupFile(name)
        file.delete()
        manager.exportTo(Uri.fromFile(file), scope).getOrThrow()
        return file
    }

    private fun import(file: File, scope: BackupScope) {
        AppDatabase.resetInstance()
        val outcome = manager.importFrom(Uri.fromFile(file)).getOrThrow()
        assertEquals(scope, outcome.scope)
        db = AppDatabase.get(context)
        repo = LedgerRepository(db)
    }

    @Test fun categoriesBackupContainsOnlyCategoriesAndRestoresThem() = runBlocking {
        val cigarettes = repo.allCategories().first { it.name == "Сигареты" }
        repo.createTransaction(TransactionKind.EXPENSE, 5000L, cigarettes.id, 1000L, null)
        val file = export(BackupScope.CATEGORIES, "categories.sqlite")

        // Journal entries survive while categories are replaced.
        db.categoryDao().insert(
            ru.consumo.app.data.db.CategoryEntity(
                kind = "EXPENSE", name = "Временная", iconKey = "🛒", parentId = null,
                isGroup = false, sortOrder = 999
            )
        )
        val temp = repo.allCategories().first { it.name == "Временная" }
        repo.deleteCategory(temp.id)
        import(file, BackupScope.CATEGORIES)

        assertTrue(db.categoryDao().getAll().any { it.name == "Сигареты" })
        assertEquals(1, db.transactionDao().getAll().size)
        // Backup file itself has no journal rows.
        val check = android.database.sqlite.SQLiteDatabase.openDatabase(
            file.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY
        )
        try {
            check.rawQuery("SELECT COUNT(*) FROM transactions", null).use { c ->
                c.moveToFirst()
                assertEquals(0, c.getInt(0))
            }
        } finally {
            check.close()
        }
    }

    @Test fun journalBackupRestoresOnlyJournalAndRelinksCategories() = runBlocking {
        val cigarettes = repo.allCategories().first { it.name == "Сигареты" }
        repo.createTransaction(TransactionKind.EXPENSE, 42000L, cigarettes.id, 1000L, "old")
        val file = export(BackupScope.JOURNAL, "journal.sqlite")

        // Wipe the journal and change categories.
        db.transactionDao().getAll().forEach { db.transactionDao().deleteById(it.id) }
        val coffee = repo.allCategories().first { it.name == "Кофе" }
        repo.createTransaction(TransactionKind.EXPENSE, 100L, coffee.id, 2000L, "new")

        import(file, BackupScope.JOURNAL)

        val txs = db.transactionDao().getAll()
        assertEquals(1, txs.size)
        assertEquals(42000L, txs.first().amountMinor)
        assertEquals("old", txs.first().note)
        val cat = db.categoryDao().getById(txs.first().categoryId)!!
        assertEquals("Сигареты", cat.name)
        assertEquals(2, db.transactionAncestorDao().forTransaction(txs.first().id).size)
        assertTrue(db.categoryDao().getAll().any { it.name == "Кофе" })
    }

    @Test fun legacyBackupWithoutMetaIsFullRestore() = runBlocking {
        val cigarettes = repo.allCategories().first { it.name == "Сигареты" }
        repo.createTransaction(TransactionKind.EXPENSE, 777L, cigarettes.id, 1000L, null)
        val file = export(BackupScope.ALL, "all.sqlite")
        // Simulate a legacy backup: strip the scope marker table.
        val raw = android.database.sqlite.SQLiteDatabase.openDatabase(
            file.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
        )
        try {
            raw.execSQL("DROP TABLE backup_meta")
        } finally {
            raw.close()
        }
        db.transactionDao().getAll().forEach { db.transactionDao().deleteById(it.id) }
        import(file, BackupScope.ALL)
        assertEquals(1, db.transactionDao().getAll().size)
        assertFalse(db.transactionDao().getAll().isEmpty())
    }
}
