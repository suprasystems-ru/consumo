package ru.consumo.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sort_order ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sort_order ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Insert
    suspend fun insert(entity: CategoryEntity): Long

    @Update
    suspend fun update(entity: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM categories WHERE parent_id = :parentId")
    suspend fun childCount(parentId: Long): Int

    @Query("UPDATE categories SET usage_count = usage_count + 1 WHERE id = :id")
    suspend fun incrementUsage(id: Long)

    @Query("SELECT * FROM categories WHERE kind = :kind AND is_group = 0 AND is_archived = 0 ORDER BY usage_count DESC, name ASC")
    suspend fun activeCategories(kind: String): List<CategoryEntity>
}

@Dao
interface ClosureDao {
    @Query("SELECT * FROM category_closure")
    suspend fun getAll(): List<CategoryClosureEntity>

    @Query("SELECT * FROM category_closure WHERE descendant_id = :descendantId ORDER BY depth ASC")
    suspend fun ancestorsOf(descendantId: Long): List<CategoryClosureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<CategoryClosureEntity>)

    @Query("DELETE FROM category_closure")
    suspend fun clear()

    @Query("DELETE FROM category_closure WHERE descendant_id = :nodeId AND depth > 0")
    suspend fun clearAncestorsOf(nodeId: Long)
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY occurred_at DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Insert
    suspend fun insert(entity: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWithId(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM transactions WHERE category_id = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int
}

@Dao
interface TransactionAncestorDao {
    @Query("SELECT * FROM transaction_ancestors WHERE transaction_id = :transactionId ORDER BY depth ASC")
    suspend fun forTransaction(transactionId: Long): List<TransactionAncestorEntity>

    @Query("SELECT * FROM transaction_ancestors")
    fun observeAll(): Flow<List<TransactionAncestorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<TransactionAncestorEntity>)

    @Query("DELETE FROM transaction_ancestors WHERE transaction_id = :transactionId")
    suspend fun clearFor(transactionId: Long)

    @Query("SELECT COUNT(*) FROM transaction_ancestors WHERE group_id = :groupId")
    suspend fun countByGroup(groupId: Long): Int
}
