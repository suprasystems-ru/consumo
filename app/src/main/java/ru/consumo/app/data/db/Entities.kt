package ru.consumo.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("parent_id"), Index("kind")]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val name: String,
    val iconKey: String,
    @androidx.room.ColumnInfo(name = "parent_id") val parentId: Long?,
    @androidx.room.ColumnInfo(name = "is_group") val isGroup: Boolean,
    @androidx.room.ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
    @androidx.room.ColumnInfo(name = "usage_count") val usageCount: Int = 0,
    @androidx.room.ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @androidx.room.ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "category_closure",
    primaryKeys = ["ancestor_id", "descendant_id"],
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["ancestor_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["descendant_id"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("descendant_id")]
)
data class CategoryClosureEntity(
    @androidx.room.ColumnInfo(name = "ancestor_id") val ancestorId: Long,
    @androidx.room.ColumnInfo(name = "descendant_id") val descendantId: Long,
    val depth: Int
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["category_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index(value = ["kind", "occurred_at"]), Index("category_id")]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    @androidx.room.ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @androidx.room.ColumnInfo(name = "category_id") val categoryId: Long,
    @androidx.room.ColumnInfo(name = "occurred_at") val occurredAt: Long,
    val note: String? = null,
    @androidx.room.ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @androidx.room.ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "transaction_ancestors",
    primaryKeys = ["transaction_id", "group_id"],
    foreignKeys = [
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transaction_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["group_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index(value = ["group_id", "transaction_id"])]
)
data class TransactionAncestorEntity(
    @androidx.room.ColumnInfo(name = "transaction_id") val transactionId: Long,
    @androidx.room.ColumnInfo(name = "group_id") val groupId: Long,
    val depth: Int
)