package ru.consumo.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.consumo.app.data.db.AppDatabase
import ru.consumo.app.data.repo.LedgerRepository
import ru.consumo.app.domain.model.Money
import ru.consumo.app.domain.model.TransactionKind

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class LedgerRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: LedgerRepository

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        repo = LedgerRepository(db)
        repo.seedIfEmpty()
    }

    @After fun tearDown() { db.close() }

    @Test fun seedCreatesTreeAndClosure() = runBlocking {
        val categories = repo.allCategories()
        assertTrue(categories.size >= 10)
        val cigarettes = categories.first { it.name == "Сигареты" }
        val ancestors = categories.filter { c -> c.isGroup && c.id != cigarettes.id }
        val closure = repo.analytics(TransactionKind.EXPENSE, null, null, null)
        assertEquals(0L, closure.totalMinor)
        assertEquals(2, db.closureDao().ancestorsOf(cigarettes.id).count { it.depth > 0 })
    }

    @Test fun createTransactionValidatesLeafCategoryAndWritesSnapshot() = runBlocking {
        val categories = repo.allCategories()
        val cigarettes = categories.first { it.name == "Сигареты" }
        val id = repo.createTransaction(TransactionKind.EXPENSE, 42000L, cigarettes.id, 1_700_000_000_000L, "test")
        val ancestors = db.transactionAncestorDao().forTransaction(id)
        assertEquals(2, ancestors.size)
        // Group cannot be used as a transaction category.
        val group = categories.first { it.name == "Продукты" }
        val fail = runCatching { repo.createTransaction(TransactionKind.EXPENSE, 100L, group.id, 1L, null) }
        assertTrue(fail.isFailure)
        // Category from another direction rejected.
        val salary = categories.first { it.name == "Зарплата" }
        val fail2 = runCatching { repo.createTransaction(TransactionKind.EXPENSE, 100L, salary.id, 1L, null) }
        assertTrue(fail2.isFailure)
    }

    @Test fun deleteAndUndoRestoresTransactionAndSnapshot() = runBlocking {
        val cigarettes = repo.allCategories().first { it.name == "Сигареты" }
        val id = repo.createTransaction(TransactionKind.EXPENSE, 5000L, cigarettes.id, 1000L, null)
        val snapshot = repo.deleteTransaction(id)
        assertNotNull(snapshot)
        assertNull(db.transactionDao().getById(id))
        repo.restoreTransaction(snapshot!!)
        assertNotNull(db.transactionDao().getById(id))
        assertEquals(2, db.transactionAncestorDao().forTransaction(id).size)
    }

    @Test fun categoryCycleIsRejectedAndTreeCanBeEdit() = runBlocking {
        val groups = repo.allCategories().filter { it.isGroup }
        val eat = groups.first { it.name == "Быт и еда" }
        val products = groups.first { it.name == "Продукты" }
        val fail = runCatching {
            repo.updateCategory(eat.id, TransactionKind.EXPENSE, eat.name, eat.iconKey, true, products.id, false)
        }
        assertTrue(fail.isFailure)
        val balanceGroupId = repo.createCategory(TransactionKind.EXPENSE, "Кредиты", "🏦", true, null)
        val categoryId = repo.createCategory(TransactionKind.EXPENSE, "Ипотека", "🏠", false, balanceGroupId)
        val depth = db.closureDao().ancestorsOf(categoryId).first { it.depth == 1 }
        assertEquals(balanceGroupId, depth.ancestorId)
    }

    @Test fun analyticsFiltersByKindPeriodAndGroup() = runBlocking {
        val categories = repo.allCategories()
        val cigarettes = categories.first { it.name == "Сигареты" }
        val products = categories.first { it.name == "Продукты" }
        val salary = categories.first { it.name == "Зарплата" }
        repo.createTransaction(TransactionKind.EXPENSE, 42000L, cigarettes.id, 1000L, null)
        repo.createTransaction(TransactionKind.EXPENSE, 26000L, cigarettes.id, 2000L, null)
        repo.createTransaction(TransactionKind.EXPENSE, 10000L, categories.first { it.name == "Метро" }.id, 3000L, null)
        repo.createTransaction(TransactionKind.INCOME, 9500000L, salary.id, 1000L, null)

        val allExpenses = repo.analytics(TransactionKind.EXPENSE, null, null, null)
        assertEquals(78000L, allExpenses.totalMinor)

        val byProducts = repo.analytics(TransactionKind.EXPENSE, null, null, products.id)
        assertEquals(68000L, byProducts.totalMinor)
        assertEquals("Сигареты", byProducts.slices.first().name)

        val byEat = repo.analytics(TransactionKind.EXPENSE, null, null, categories.first { it.name == "Быт и еда" }.id)
        assertEquals(68000L, byEat.totalMinor)

        val period = repo.analytics(TransactionKind.EXPENSE, 1500L, 2500L, null)
        assertEquals(26000L, period.totalMinor)

        val incomes = repo.analytics(TransactionKind.INCOME, null, null, null)
        assertEquals(9500000L, incomes.totalMinor)
    }

    @Test fun topCategoriesFavourUsageAndLimitFive() = runBlocking {
        val categories = repo.allCategories()
        val cigarettes = categories.first { it.name == "Сигареты" }
        repeat(3) { repo.createTransaction(TransactionKind.EXPENSE, 100L, cigarettes.id, 1000L + it, null) }
        val top = repo.topCategories(TransactionKind.EXPENSE)
        assertEquals(5, top.size)
        assertEquals("Сигареты", top.first().name)
    }

    @Test fun transactionListExposesGroupTrailAndUpdatesAfterTreeChange() = runBlocking {
        val categories = repo.allCategories()
        val cigarettes = categories.first { it.name == "Сигареты" }
        val products = categories.first { it.name == "Продукты" }
        val eat = categories.first { it.name == "Быт и еда" }
        val id = repo.createTransaction(TransactionKind.EXPENSE, 42000L, cigarettes.id, 1000L, null)
        // Move category to root: history keeps snapshot groups.
        repo.updateCategory(cigarettes.id, TransactionKind.EXPENSE, cigarettes.name, cigarettes.iconKey, false, null, false)
        val view = repo.transactions.first().first { it.id == id }
        assertEquals(listOf(products.name, eat.name), view.groupTrail.map { it.name })
        assertEquals(Money.format(42000L), Money.format(view.amountMinor))
    }

    @Test fun choosingCategoryAsParentPromotesItToGroup() = runBlocking {
        val a = repo.createCategory(TransactionKind.EXPENSE, "A", "a", false, null)
        val b = repo.createCategory(TransactionKind.EXPENSE, "B", "b", false, null)
        repo.updateCategory(b, TransactionKind.EXPENSE, "B", "b", isGroup = false, parentId = a, isArchived = false)
        val parent = repo.allCategories().first { it.id == a }
        assertEquals(true, parent.isGroup)
        val child = repo.allCategories().first { it.id == b }
        assertEquals(a, child.parentId)
    }

    @Test fun hierarchicalAnalyticsAggregatesAndSelectionFilters() = runBlocking {
        val categories = repo.allCategories()
        val eat = categories.first { it.name == "Быт и еда" }
        val products = categories.first { it.name == "Продукты" }
        val cigarettes = categories.first { it.name == "Сигареты" }
        val coffee = categories.first { it.name == "Кофе" }
        val metro = categories.first { it.name == "Метро" }
        repo.createTransaction(TransactionKind.EXPENSE, 42000L, cigarettes.id, 1000L, null)
        repo.createTransaction(TransactionKind.EXPENSE, 30000L, coffee.id, 2000L, null)
        repo.createTransaction(TransactionKind.EXPENSE, 10000L, metro.id, 3000L, null)

        val full = repo.analyticsSelected(TransactionKind.EXPENSE, null, null, null)
        assertEquals(82000L, full.totalMinor)
        val rootNames = full.roots.map { it.name }
        assertTrue(rootNames.containsAll(listOf("Быт и еда", "Метро")))
        val eatNode = full.roots.first { it.name == "Быт и еда" }
        assertEquals(72000L, eatNode.amountMinor)
        val productsNode = eatNode.children.first { it.name == "Продукты" }
        assertEquals(72000L, productsNode.amountMinor)
        assertEquals(setOf("Сигареты", "Кофе"), productsNode.children.map { it.name }.toSet())

        val onlyProducts = repo.analyticsSelected(TransactionKind.EXPENSE, null, null, setOf(products.id))
        assertEquals(72000L, onlyProducts.totalMinor)
        val onlyCoffee = repo.analyticsSelected(TransactionKind.EXPENSE, null, null, setOf(coffee.id))
        assertEquals(30000L, onlyCoffee.totalMinor)
        val both = repo.analyticsSelected(TransactionKind.EXPENSE, null, null, setOf(coffee.id, metro.id))
        assertEquals(40000L, both.totalMinor)
        val parentAndChild = repo.analyticsSelected(TransactionKind.EXPENSE, null, null, setOf(products.id, coffee.id))
        assertEquals(72000L, parentAndChild.totalMinor)
    }

    @Test fun deleteCategoryBlockedWhenUsed() = runBlocking {
        val cigarettes = repo.allCategories().first { it.name == "Сигареты" }
        repo.createTransaction(TransactionKind.EXPENSE, 100L, cigarettes.id, 1000L, null)
        val result = repo.deleteCategory(cigarettes.id)
        assertTrue(result.isFailure)
        val products = repo.allCategories().first { it.name == "Продукты" }
        assertTrue(repo.deleteCategory(products.id).isFailure)
    }
}