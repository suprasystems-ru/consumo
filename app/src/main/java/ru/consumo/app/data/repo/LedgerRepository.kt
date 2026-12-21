package ru.consumo.app.data.repo

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ru.consumo.app.data.db.AppDatabase
import ru.consumo.app.data.db.CategoryClosureEntity
import ru.consumo.app.data.db.CategoryEntity
import ru.consumo.app.data.db.TransactionAncestorEntity
import ru.consumo.app.data.db.TransactionEntity
import ru.consumo.app.domain.model.AnalyticsNode
import ru.consumo.app.domain.model.AnalyticsSlice
import ru.consumo.app.domain.model.AnalyticsSummary
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.CategoryRef
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.domain.model.TransactionSnapshot
import ru.consumo.app.domain.model.TransactionView
import ru.consumo.app.domain.model.Tree

class LedgerRepository(private val db: AppDatabase) {
    private val categoryDao = db.categoryDao()
    private val closureDao = db.closureDao()
    private val transactionDao = db.transactionDao()
    private val ancestorDao = db.transactionAncestorDao()

    val categories: Flow<List<CategoryNode>> = categoryDao.observeAll().map { list ->
        Tree.computeDepths(list.map { it.toNode(0) })
    }

    val transactions: Flow<List<TransactionView>> = combine(
        transactionDao.observeAll(),
        categoryDao.observeAll(),
        ancestorDao.observeAll()
    ) { txs, cats, ancestors ->
        val byId = cats.associateBy { it.id }
        val ancestorsByTx = ancestors.groupBy { it.transactionId }
        txs.mapNotNull { tx -> toView(tx, byId, ancestorsByTx[tx.id].orEmpty()) }
    }

    val groups: Flow<List<CategoryNode>> = categories.map { list -> list.filter { it.isGroup } }

    suspend fun transactionsSnapshot(): List<TransactionView> = transactions.first()

    suspend fun seedIfEmpty() {
        db.withTransaction {
            if (categoryDao.getAll().isNotEmpty()) return@withTransaction
            suspend fun add(
                kind: TransactionKind,
                name: String,
                icon: String,
                isGroup: Boolean,
                parentId: Long?,
                order: Int
            ): Long = categoryDao.insert(
                CategoryEntity(
                    kind = kind.storage,
                    name = name,
                    iconKey = icon,
                    parentId = parentId,
                    isGroup = isGroup,
                    sortOrder = order
                )
            )
            val eat = add(TransactionKind.EXPENSE, "Быт и еда", "🛒", true, null, 0)
            val products = add(TransactionKind.EXPENSE, "Продукты", "🍕", true, eat, 1)
            add(TransactionKind.EXPENSE, "Сигареты", "🚬", false, products, 2)
            add(TransactionKind.EXPENSE, "Кофе", "☕", false, products, 3)
            add(TransactionKind.EXPENSE, "Метро", "🚇", false, null, 4)
            add(TransactionKind.EXPENSE, "Связь", "⚡", false, null, 5)
            add(TransactionKind.EXPENSE, "Аптека", "💊", false, null, 6)
            val income = add(TransactionKind.INCOME, "Доход", "💼", true, null, 7)
            add(TransactionKind.INCOME, "Зарплата", "💼", false, income, 8)
            add(TransactionKind.INCOME, "Бонусы", "🎁", false, income, 9)
            rebuildClosureInternal()
        }
    }

    suspend fun allCategories(): List<CategoryEntity> = categoryDao.getAll()

    suspend fun createCategory(
        kind: TransactionKind,
        name: String,
        iconKey: String,
        isGroup: Boolean,
        parentId: Long?
    ): Long = db.withTransaction {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Введите название" }
        require(iconKey.isNotBlank()) { "Выберите пиктограмму" }
        validateParent(kind, parentId, selfId = null)
        val maxOrder = categoryDao.getAll().maxOfOrNull { it.sortOrder } ?: 0
        val id = categoryDao.insert(
            CategoryEntity(
                kind = kind.storage,
                name = trimmed,
                iconKey = iconKey,
                parentId = parentId,
                isGroup = isGroup,
                sortOrder = maxOrder + 1
            )
        )
        rebuildClosureInternal()
        id
    }

    suspend fun updateCategory(
        id: Long,
        kind: TransactionKind,
        name: String,
        iconKey: String,
        isGroup: Boolean,
        parentId: Long?,
        isArchived: Boolean
    ) = db.withTransaction {
        val existing = categoryDao.getById(id) ?: error("Элемент не найден")
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Введите название" }
        require(iconKey.isNotBlank()) { "Выберите пиктограмму" }
        if (existing.kind != kind.storage && existing.usageCount > 0) {
            error("Нельзя менять направление у используемого элемента")
        }
        if (existing.isGroup && !isGroup && categoryDao.childCount(id) > 0) {
            error("Сначала перенесите вложенные элементы")
        }
        if (isArchived && isGroup) {
            val hasActiveChildren = categoryDao.getAll().any { it.parentId == id && !it.isArchived }
            if (hasActiveChildren) error("В группе есть активные элементы")
        }
        validateParent(kind, parentId, selfId = id)
        categoryDao.update(
            existing.copy(
                kind = kind.storage,
                name = trimmed,
                iconKey = iconKey,
                parentId = parentId,
                isGroup = isGroup,
                isArchived = isArchived
            )
        )
        rebuildClosureInternal()
    }

    suspend fun setCategoryArchived(id: Long, archived: Boolean) {
        val existing = categoryDao.getById(id) ?: return
        categoryDao.update(existing.copy(isArchived = archived))
    }

    suspend fun deleteCategory(id: Long): Result<Unit> = runCatching {
        db.withTransaction {
            categoryDao.getById(id) ?: error("Элемент не найден")
            if (categoryDao.childCount(id) > 0) error("Нельзя удалить: есть вложенные элементы")
            if (transactionDao.countByCategory(id) > 0) error("Нельзя удалить: есть операции")
            if (ancestorDao.countByGroup(id) > 0) error("Нельзя удалить: группа используется в истории операций")
            categoryDao.deleteById(id)
            rebuildClosureInternal()
        }
    }

    private suspend fun validateParent(kind: TransactionKind, parentId: Long?, selfId: Long?) {
        if (parentId == null) return
        val parent = categoryDao.getById(parentId) ?: error("Группа не найдена")
        if (parent.kind != kind.storage) error("Направление группы не совпадает")
        if (parent.isArchived) error("Группа в архиве")
        if (selfId != null) {
            val nodes = categoryDao.getAll().map { it.toNode(0) }
            if (Tree.isSelfOrDescendant(nodes, selfId, parentId)) {
                error("Нельзя вложить элемент в самого себя или в своего потомка")
            }
        }
        // A plain category can become a group simply by being chosen as a parent.
        if (!parent.isGroup) {
            categoryDao.update(parent.copy(isGroup = true))
        }
    }

    private suspend fun rebuildClosureInternal() {
        val nodes = categoryDao.getAll().map { it.toNode(0) }
        closureDao.clear()
        closureDao.insertAll(
            Tree.buildClosure(nodes).map { (a, d, depth) ->
                CategoryClosureEntity(ancestorId = a, descendantId = d, depth = depth)
            }
        )
    }

    suspend fun topCategories(kind: TransactionKind, limit: Int = 5): List<CategoryEntity> {
        val all = categoryDao.getAll()
        val parentIds = all.mapNotNull { it.parentId }.toSet()
        return all.filter {
            it.kind == kind.storage &&
                !it.isGroup &&
                !it.isArchived &&
                it.id !in parentIds
        }
            .sortedWith(compareByDescending<CategoryEntity> { it.usageCount }.thenBy { it.name })
            .take(limit)
    }

    suspend fun allLeafCategories(kind: TransactionKind): List<CategoryEntity> {
        val all = categoryDao.getAll()
        val parentIds = all.mapNotNull { it.parentId }.toSet()
        return all.filter {
            it.kind == kind.storage && !it.isGroup && !it.isArchived && it.id !in parentIds
        }.sortedBy { it.name }
    }

    private suspend fun validateLeafCategory(categoryId: Long, kind: TransactionKind): CategoryEntity {
        val category = categoryDao.getById(categoryId) ?: error("Категория не найдена")
        if (category.isGroup) error("Выберите категорию, а не группу")
        if (category.isArchived) error("Категория в архиве")
        if (category.kind != kind.storage) error("Категория относится к другому направлению")
        if (categoryDao.childCount(categoryId) > 0) error("Выберите конечную категорию")
        return category
    }

    private suspend fun writeSnapshot(transactionId: Long, categoryId: Long) {
        ancestorDao.clearFor(transactionId)
        val ancestors = closureDao.ancestorsOf(categoryId).filter { it.depth > 0 }
        val nodesById = categoryDao.getAll().associateBy { it.id }
        val rows = ancestors.mapNotNull { a ->
            val node = nodesById[a.ancestorId]
            if (node != null && node.isGroup) {
                TransactionAncestorEntity(transactionId = transactionId, groupId = a.ancestorId, depth = a.depth)
            } else null
        }
        if (rows.isNotEmpty()) ancestorDao.insertAll(rows)
    }

    suspend fun createTransaction(
        kind: TransactionKind,
        amountMinor: Long,
        categoryId: Long,
        occurredAt: Long,
        note: String?
    ): Long = db.withTransaction {
        require(amountMinor > 0) { "Сумма должна быть больше нуля" }
        validateLeafCategory(categoryId, kind)
        val now = System.currentTimeMillis()
        val id = transactionDao.insert(
            TransactionEntity(
                kind = kind.storage,
                amountMinor = amountMinor,
                categoryId = categoryId,
                occurredAt = occurredAt,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = now,
                updatedAt = now
            )
        )
        writeSnapshot(id, categoryId)
        categoryDao.incrementUsage(categoryId)
        id
    }

    suspend fun updateTransaction(
        id: Long,
        kind: TransactionKind,
        amountMinor: Long,
        categoryId: Long,
        occurredAt: Long,
        note: String?
    ) = db.withTransaction {
        require(amountMinor > 0) { "Сумма должна быть больше нуля" }
        val existing = transactionDao.getById(id) ?: error("Операция не найдена")
        validateLeafCategory(categoryId, kind)
        transactionDao.update(
            existing.copy(
                kind = kind.storage,
                amountMinor = amountMinor,
                categoryId = categoryId,
                occurredAt = occurredAt,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
                updatedAt = System.currentTimeMillis()
            )
        )
        writeSnapshot(id, categoryId)
        if (existing.categoryId != categoryId) categoryDao.incrementUsage(categoryId)
    }

    suspend fun deleteTransaction(id: Long): TransactionSnapshot? = db.withTransaction {
        val tx = transactionDao.getById(id) ?: return@withTransaction null
        val ancestors = ancestorDao.forTransaction(id).map { it.groupId to it.depth }
        transactionDao.deleteById(id)
        TransactionSnapshot(
            id = tx.id,
            kind = TransactionKind.fromStorage(tx.kind),
            amountMinor = tx.amountMinor,
            categoryId = tx.categoryId,
            occurredAt = tx.occurredAt,
            note = tx.note,
            createdAt = tx.createdAt,
            updatedAt = tx.updatedAt,
            ancestors = ancestors
        )
    }

    suspend fun restoreTransaction(snapshot: TransactionSnapshot) = db.withTransaction {
        val exists = transactionDao.getById(snapshot.id)
        if (exists == null) {
            transactionDao.insertWithId(
                TransactionEntity(
                    id = snapshot.id,
                    kind = snapshot.kind.storage,
                    amountMinor = snapshot.amountMinor,
                    categoryId = snapshot.categoryId,
                    occurredAt = snapshot.occurredAt,
                    note = snapshot.note,
                    createdAt = snapshot.createdAt,
                    updatedAt = snapshot.updatedAt
                )
            )
            if (snapshot.ancestors.isNotEmpty()) {
                ancestorDao.insertAll(
                    snapshot.ancestors.map { (groupId, depth) ->
                        TransactionAncestorEntity(transactionId = snapshot.id, groupId = groupId, depth = depth)
                    }
                )
            }
        }
    }

    suspend fun analytics(
        kind: TransactionKind,
        fromMillis: Long?,
        toMillis: Long?,
        groupId: Long?
    ): AnalyticsSummary = analyticsSelected(kind, fromMillis, toMillis, groupId?.let { setOf(it) })

    suspend fun analyticsSelected(
        kind: TransactionKind,
        fromMillis: Long?,
        toMillis: Long?,
        selectedIds: Set<Long>?
    ): AnalyticsSummary {
        val all = transactionDao.getAll()
        val txs = all.filter {
            it.kind == kind.storage &&
                (fromMillis == null || it.occurredAt >= fromMillis) &&
                (toMillis == null || it.occurredAt <= toMillis)
        }
        val nodes = categoryDao.getAll().filter { it.kind == kind.storage }
        val allNodes = nodes.associateBy { it.id }
        val filtered: List<TransactionEntity> = if (selectedIds.isNullOrEmpty()) txs else {
            val allowed = HashSet<Long>(selectedIds)
            nodes.forEach { node ->
                val ancestors = closureDao.ancestorsOf(node.id).filter { it.depth > 0 }.map { it.ancestorId }
                if (ancestors.any { it in selectedIds }) allowed.add(node.id)
            }
            txs.filter { it.categoryId in allowed }
        }
        val total = filtered.sumOf { it.amountMinor }
        val ownByCategory = filtered.groupBy { it.categoryId }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        val slices = ownByCategory.map { (categoryId, amount) ->
            val cat = allNodes[categoryId]
            AnalyticsSlice(
                key = categoryId.toString(),
                name = cat?.name ?: "—",
                iconKey = cat?.iconKey ?: "•",
                amountMinor = amount,
                share = if (total > 0) amount.toFloat() / total.toFloat() else 0f
            )
        }.sortedByDescending { it.amountMinor }
        val childrenByParent = nodes.groupBy { it.parentId }
        fun build(parentId: Long?): List<AnalyticsNode> {
            return childrenByParent[parentId].orEmpty().mapNotNull { node ->
                val children = build(node.id)
                val amount = (ownByCategory[node.id] ?: 0L) + children.sumOf { it.amountMinor }
                if (amount <= 0L) return@mapNotNull null
                AnalyticsNode(
                    id = node.id,
                    name = node.name,
                    iconKey = node.iconKey,
                    amountMinor = amount,
                    share = if (total > 0) amount.toFloat() / total.toFloat() else 0f,
                    isGroup = node.isGroup || children.isNotEmpty(),
                    children = children
                )
            }.sortedByDescending { it.amountMinor }
        }
        return AnalyticsSummary(totalMinor = total, slices = slices, roots = build(null))
    }

    private fun toView(
        tx: TransactionEntity,
        byId: Map<Long, CategoryEntity>,
        ancestors: List<TransactionAncestorEntity>
    ): TransactionView? {
        val cat = byId[tx.categoryId] ?: return null
        val trail = ancestors.sortedBy { it.depth }.mapNotNull { anc ->
            byId[anc.groupId]?.let { g ->
                CategoryRef(id = g.id, name = g.name, iconKey = g.iconKey, isGroup = g.isGroup)
            }
        }
        return TransactionView(
            id = tx.id,
            kind = TransactionKind.fromStorage(tx.kind),
            amountMinor = tx.amountMinor,
            categoryId = tx.categoryId,
            categoryName = cat.name,
            categoryIcon = cat.iconKey,
            groupTrail = trail,
            occurredAt = tx.occurredAt,
            note = tx.note
        )
    }
}

private fun CategoryEntity.toNode(depth: Int) = CategoryNode(
    id = id,
    kind = TransactionKind.fromStorage(kind),
    name = name,
    iconKey = iconKey,
    parentId = parentId,
    isGroup = isGroup,
    isArchived = isArchived,
    usageCount = usageCount,
    sortOrder = sortOrder,
    createdAt = createdAt,
    depth = depth
)