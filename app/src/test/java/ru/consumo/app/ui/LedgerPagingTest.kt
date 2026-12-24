package ru.consumo.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.domain.model.TransactionView
import java.util.Calendar

class LedgerPagingTest {
    private fun tx(id: Long, at: Long, categoryId: Long = 1L) = TransactionView(
        id = id,
        kind = TransactionKind.EXPENSE,
        amountMinor = 100L,
        categoryId = categoryId,
        categoryName = "Cat$categoryId",
        categoryIcon = "x",
        groupTrail = emptyList(),
        occurredAt = at,
        note = null
    )

    private fun cat(id: Long, name: String, usage: Int, kind: TransactionKind = TransactionKind.EXPENSE, parentId: Long? = null, isGroup: Boolean = false) = CategoryNode(
        id = id, kind = kind, name = name, iconKey = "x", parentId = parentId,
        isGroup = isGroup, isArchived = false, usageCount = usage, sortOrder = 0, createdAt = 0L
    )

    private fun millis(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            set(year, month, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test fun pageSliceSplitsByHundredAndClampsPage() {
        val items = (1..250).toList()
        val first = pageSlice(items, 0)
        assertEquals(100, first.items.size)
        assertEquals(0, first.page)
        assertEquals(3, first.pageCount)
        assertEquals(1, first.items.first())

        val last = pageSlice(items, 2)
        assertEquals(50, last.items.size)
        assertEquals(250, last.items.last())

        val overflow = pageSlice(items, 99)
        assertEquals(2, overflow.page)
        assertEquals(50, overflow.items.size)

        val negative = pageSlice(items, -5)
        assertEquals(0, negative.page)
        assertEquals(100, negative.items.size)
    }

    @Test fun pageSliceHandlesEmptyAndSmallLists() {
        val empty = pageSlice(emptyList<Int>(), 0)
        assertTrue(empty.items.isEmpty())
        assertEquals(1, empty.pageCount)
        assertEquals(0, empty.page)

        val small = pageSlice((1..100).toList(), 0)
        assertEquals(1, small.pageCount)
        assertEquals(100, small.items.size)
        assertEquals(2, pageSlice((1..101).toList(), 0).pageCount)
    }

    @Test fun ledgerRowsInsertDateHeaderPerDay() {
        val now = millis(2026, Calendar.DECEMBER, 24, 18)
        val todayA = millis(2026, Calendar.DECEMBER, 24, 12)
        val todayB = millis(2026, Calendar.DECEMBER, 24, 9)
        val yesterday = millis(2026, Calendar.DECEMBER, 23, 20)
        val older = millis(2026, Calendar.DECEMBER, 20, 8)
        val txs = listOf(tx(1, todayA), tx(2, todayB), tx(3, yesterday), tx(4, older))

        val rows = buildLedgerRows(txs, now, "Сегодня", "Вчера")
        assertEquals(7, rows.size)
        assertEquals(LedgerRow.DateHeader("2026-12-24", "Сегодня"), rows[0])
        assertEquals(LedgerRow.Entry(txs[0]), rows[1])
        assertEquals(LedgerRow.Entry(txs[1]), rows[2])
        assertEquals(LedgerRow.DateHeader("2026-12-23", "Вчера"), rows[3])
        assertEquals(LedgerRow.Entry(txs[2]), rows[4])
        assertEquals(LedgerRow.DateHeader("2026-12-20", "20.12.2026"), rows[5])
        assertEquals(LedgerRow.Entry(txs[3]), rows[6])
    }

    @Test fun ledgerRowsEmptyForNoTransactions() {
        assertTrue(buildLedgerRows(emptyList(), 0L, "Сегодня", "Вчера").isEmpty())
    }

    @Test fun gridCategoriesAreLeavesOfKindSortedByUsageThenName() {
        val all = listOf(
            cat(1, "Быт", 0, isGroup = true),
            cat(2, "Продукты", 0, parentId = 1, isGroup = true),
            cat(3, "Кофе", 1, parentId = 2),
            cat(4, "Метро", 5),
            cat(5, "Аптека", 5),
            cat(6, "Сигареты", 0, parentId = 2),
            cat(7, "Зарплата", 99, kind = TransactionKind.INCOME),
            cat(8, "Группа-родитель", 0, isGroup = true),
            cat(9, "Ребёнок", 3, parentId = 8)
        )
        val grid = gridCategories(all, TransactionKind.EXPENSE)
        assertEquals(listOf("Аптека", "Метро", "Ребёнок", "Кофе", "Сигареты"), grid.map { it.name })
    }
}
