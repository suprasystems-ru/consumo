package ru.consumo.app.domain.model

enum class TransactionKind(val storage: String) {
    EXPENSE("EXPENSE"),
    INCOME("INCOME");

    val label: String get() = if (this == EXPENSE) "Расход" else "Доход"

    companion object {
        fun fromStorage(value: String): TransactionKind =
            entries.firstOrNull { it.storage == value } ?: EXPENSE
    }
}

data class CategoryNode(
    val id: Long,
    val kind: TransactionKind,
    val name: String,
    val iconKey: String,
    val parentId: Long?,
    val isGroup: Boolean,
    val isArchived: Boolean,
    val usageCount: Int,
    val sortOrder: Int,
    val createdAt: Long,
    val depth: Int = 0
) {
    val isSelectableCategory: Boolean get() = !isGroup && !isArchived
}

data class CategoryRef(
    val id: Long,
    val name: String,
    val iconKey: String,
    val isGroup: Boolean
)

data class TransactionView(
    val id: Long,
    val kind: TransactionKind,
    val amountMinor: Long,
    val categoryId: Long,
    val categoryName: String,
    val categoryIcon: String,
    val groupTrail: List<CategoryRef>,
    val occurredAt: Long,
    val note: String?
)

data class TransactionSnapshot(
    val id: Long,
    val kind: TransactionKind,
    val amountMinor: Long,
    val categoryId: Long,
    val occurredAt: Long,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val ancestors: List<Pair<Long, Int>>
)

data class AnalyticsSlice(
    val key: String,
    val name: String,
    val iconKey: String,
    val amountMinor: Long,
    val share: Float
)

data class AnalyticsNode(
    val id: Long,
    val name: String,
    val iconKey: String,
    val amountMinor: Long,
    val share: Float,
    val isGroup: Boolean,
    val children: List<AnalyticsNode>
)

data class AnalyticsSummary(
    val totalMinor: Long,
    val slices: List<AnalyticsSlice>,
    val roots: List<AnalyticsNode> = emptyList()
)