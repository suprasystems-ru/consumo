package ru.consumo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.Money
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.domain.model.Tree

class MoneyTest {
    @Test fun parsesWholeAndFraction() {
        assertEquals(123456L, Money.parseToMinor("1 234,56"))
        assertEquals(8430L, Money.parseToMinor("84.3"))
        assertEquals(500L, Money.parseToMinor("5"))
    }

    @Test fun rejectsZeroNegativeAndGarbage() {
        assertNull(Money.parseToMinor("0"))
        assertNull(Money.parseToMinor("-10"))
        assertNull(Money.parseToMinor("abc"))
        assertNull(Money.parseToMinor("12.345"))
        assertNull(Money.parseToMinor(""))
    }

    @Test fun formatsWithSpacesAndTwoDigits() {
        assertEquals("84 320.00", Money.format(8432000L))
        assertEquals("1 250.05", Money.format(125005L))
        assertEquals("-1 250.00", Money.format(-125000L))
    }

    @Test fun signedFormatRespectsKind() {
        assertEquals("-420.00", Money.formatSigned(TransactionKind.EXPENSE, 42000L))
        assertEquals("+95 000.00", Money.formatSigned(TransactionKind.INCOME, 9500000L))
    }
}

class TreeTest {
    private fun node(id: Long, parentId: Long?, isGroup: Boolean = true) = CategoryNode(
        id = id, kind = TransactionKind.EXPENSE, name = "n$id", iconKey = "x",
        parentId = parentId, isGroup = isGroup, isArchived = false, usageCount = 0,
        sortOrder = 0, createdAt = 0
    )

    @Test fun closureContainsSelfAndAncestors() {
        val nodes = listOf(
            node(1, null),
            node(2, 1),
            node(3, 2, isGroup = false)
        )
        val closure = Tree.buildClosure(nodes).toSet()
        assertEquals(true, Triple(3L, 3L, 0) in closure)
        assertEquals(true, Triple(2L, 3L, 1) in closure)
        assertEquals(true, Triple(1L, 3L, 2) in closure)
        assertEquals(true, Triple(1L, 2L, 1) in closure)
        assertEquals(false, Triple(3L, 1L, 1) in closure)
    }

    @Test fun cycleDetectionRejectsSelfAndDescendants() {
        val nodes = listOf(node(1, null), node(2, 1), node(3, 2), node(4, null))
        assertEquals(true, Tree.isSelfOrDescendant(nodes, 1, 1))
        assertEquals(true, Tree.isSelfOrDescendant(nodes, 1, 3))
        assertEquals(false, Tree.isSelfOrDescendant(nodes, 3, 1))
        assertEquals(false, Tree.isSelfOrDescendant(nodes, 1, 4))
    }

    @Test fun computeDepthsCountsChain() {
        val nodes = listOf(node(1, null), node(2, 1), node(3, 2, isGroup = false))
        val depths = Tree.computeDepths(nodes).associate { it.id to it.depth }
        assertEquals(0, depths[1])
        assertEquals(1, depths[2])
        assertEquals(2, depths[3])
    }
}
