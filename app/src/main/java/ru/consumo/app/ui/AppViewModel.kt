package ru.consumo.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.consumo.app.MainActivity
import ru.consumo.app.data.db.AppDatabase
import ru.consumo.app.data.repo.BackupScope
import ru.consumo.app.data.repo.BackupManager
import ru.consumo.app.data.repo.LedgerRepository
import ru.consumo.app.domain.model.AnalyticsSummary
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.domain.model.TransactionSnapshot
import ru.consumo.app.domain.model.TransactionView

data class LedgerFilter(
    val kind: TransactionKind? = null,
    val groupId: Long? = null
)

data class AnalyticsFilter(
    val kind: TransactionKind = TransactionKind.EXPENSE,
    val periodKey: String = PERIOD_ALL,
    val customFrom: Long? = null,
    val customTo: Long? = null,
    val selectedIds: Set<Long> = emptySet()
)

const val PERIOD_ALL = "ALL"
const val PERIOD_TODAY = "TODAY"
const val PERIOD_WEEK = "WEEK"
const val PERIOD_MONTH = "MONTH"
const val PERIOD_CUSTOM = "CUSTOM"

data class AppUiState(
    val categories: List<CategoryNode> = emptyList(),
    val transactions: List<TransactionView> = emptyList(),
    val analytics: AnalyticsSummary = AnalyticsSummary(0, emptyList()),
    val ledgerFilter: LedgerFilter = LedgerFilter(),
    val analyticsFilter: AnalyticsFilter = AnalyticsFilter(),
    val message: String? = null,
    val restoredTransaction: TransactionSnapshot? = null
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val dbFileExistedAtStart = application.getDatabasePath(AppDatabase.DB_NAME).exists()
    private val prefs = application.getSharedPreferences("consumo_prefs", android.content.Context.MODE_PRIVATE)
    private val db = AppDatabase.get(application)
    private val repo = LedgerRepository(db)
    private val backupManager = BackupManager(application)

    private val ledgerFilter = MutableStateFlow(LedgerFilter())
    private val analyticsFilter = MutableStateFlow(AnalyticsFilter())
    private val message = MutableStateFlow<String?>(null)
    private val language = MutableStateFlow(AppLanguage.fromCode(prefs.getString("lang", null)))
    val languageState: StateFlow<AppLanguage> = language
    private val analytics = MutableStateFlow(AnalyticsSummary(0, emptyList()))
    val analyticsState: StateFlow<AnalyticsSummary> = analytics
    private var dbGeneration = 0

    private val repoCategories: StateFlow<List<CategoryNode>> = repo.categories
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val repoTransactions: StateFlow<List<TransactionView>> = repo.transactions
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categories: StateFlow<List<CategoryNode>> = repoCategories

    private val _categories = MutableStateFlow<List<CategoryNode>>(emptyList())
    val categoriesState: StateFlow<List<CategoryNode>> = _categories

    private val _transactions = MutableStateFlow<List<TransactionView>>(emptyList())
    val transactionsState: StateFlow<List<TransactionView>> = _transactions

    private val _restoredTransaction = MutableStateFlow<TransactionSnapshot?>(null)
    val restoredTransaction: StateFlow<TransactionSnapshot?> = _restoredTransaction.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val messages: StateFlow<String?> = _message

    init {
        viewModelScope.launch {
            if (!prefs.getBoolean(KEY_SEEDED, false)) {
                if (!dbFileExistedAtStart) repo.seedIfEmpty()
                prefs.edit().putBoolean(KEY_SEEDED, true).apply()
            }
            repo.categories.collect { list ->
                _categories.value = list
                refreshAnalytics()
            }
        }
        viewModelScope.launch {
            repo.transactions.collect { list ->
                _transactions.value = list
                refreshAnalytics()
            }
        }
        viewModelScope.launch {
            analyticsFilter.collect { refreshAnalytics() }
        }
    }

    val ledgerFilterState = ledgerFilter
    val analyticsFilterState = analyticsFilter

    fun setLedgerFilter(filter: LedgerFilter) {
        ledgerFilter.value = filter
    }

    fun setAnalyticsFilter(filter: AnalyticsFilter) {
        analyticsFilter.value = filter
    }

    fun filteredTransactions(): List<TransactionView> {
        val f = ledgerFilter.value
        val groups = _categories.value
        val ancestorsByNode = ancestorsMap(groups)
        return _transactions.value.filter { tx ->
            if (f.kind != null && tx.kind != f.kind) return@filter false
            if (f.groupId != null) {
                val nodeAncestors = ancestorsByNode[tx.categoryId].orEmpty()
                val snapshotMatch = tx.groupTrail.any { it.id == f.groupId }
                if (f.groupId !in nodeAncestors && !snapshotMatch) return@filter false
            }
            true
        }
    }

    fun balanceMinor(): Long =
        _transactions.value.sumOf { if (it.kind == TransactionKind.INCOME) it.amountMinor else -it.amountMinor }

    private fun ancestorsMap(nodes: List<CategoryNode>): Map<Long, Set<Long>> {
        val byId = nodes.associateBy { it.id }
        return nodes.associate { node ->
            val set = HashSet<Long>()
            var parent = node.parentId
            var guard = 0
            while (parent != null && guard < 64) {
                if (!set.add(parent)) break
                parent = byId[parent]?.parentId
                guard++
            }
            node.id to set
        }
    }

    private suspend fun refreshAnalytics() {
        val f = analyticsFilter.value
        val (from, to) = periodBounds(f)
        val result = repo.analyticsSelected(f.kind, from, to, f.selectedIds.takeIf { it.isNotEmpty() })
        analytics.value = result
    }

    private fun periodBounds(f: AnalyticsFilter): Pair<Long?, Long?> {
        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance()
        return when (f.periodKey) {
            PERIOD_TODAY -> {
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                cal.set(java.util.Calendar.MINUTE, 0)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                val end = start + 24L * 60 * 60 * 1000 - 1
                start to end
            }
            PERIOD_WEEK -> {
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                cal.set(java.util.Calendar.MINUTE, 0)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                cal.add(java.util.Calendar.DAY_OF_YEAR, -6)
                cal.timeInMillis to now
            }
            PERIOD_MONTH -> {
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                cal.set(java.util.Calendar.MINUTE, 0)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
                cal.timeInMillis to now
            }
            PERIOD_CUSTOM -> f.customFrom to f.customTo
            else -> null to null
        }
    }

    fun analyticsSummary(): AnalyticsSummary = analytics.value

    fun topCategories(kind: TransactionKind): List<CategoryNode> {
        val nodes = categoriesState.value
        val parentIds = nodes.mapNotNull { it.parentId }.toSet()
        return nodes.filter {
            it.kind == kind && !it.isGroup && !it.isArchived && it.id !in parentIds
        }.sortedWith(compareByDescending<CategoryNode> { it.usageCount }.thenBy { it.name }).take(5)
    }

    fun leafCategories(kind: TransactionKind): List<CategoryNode> {
        val nodes = categoriesState.value
        val parentIds = nodes.mapNotNull { it.parentId }.toSet()
        return nodes.filter {
            it.kind == kind && !it.isGroup && !it.isArchived && it.id !in parentIds
        }.sortedBy { it.name }
    }

    fun groupTrail(categoryId: Long): List<CategoryNode> {
        val byId = categoriesState.value.associateBy { it.id }
        val result = ArrayList<CategoryNode>()
        var parent = byId[categoryId]?.parentId
        var guard = 0
        while (parent != null && guard < 64) {
            val node = byId[parent] ?: break
            result.add(node)
            parent = node.parentId
            guard++
        }
        return result.reversed()
    }

    fun createTransaction(
        kind: TransactionKind,
        amountMinor: Long,
        categoryId: Long,
        occurredAt: Long,
        note: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                repo.createTransaction(kind, amountMinor, categoryId, occurredAt, note)
            }.onSuccess { onDone() }.onFailure { _message.value = tr(it.message ?: "save_error") }
        }
    }

    fun updateTransaction(
        id: Long,
        kind: TransactionKind,
        amountMinor: Long,
        categoryId: Long,
        occurredAt: Long,
        note: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                repo.updateTransaction(id, kind, amountMinor, categoryId, occurredAt, note)
            }.onSuccess { onDone() }.onFailure { _message.value = tr(it.message ?: "save_error") }
        }
    }

    fun deleteTransaction(id: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val snapshot = repo.deleteTransaction(id)
            _restoredTransaction.value = snapshot
            _message.value = tr("record_deleted")
            onDeleted()
        }
    }

    fun undoDelete() {
        val snapshot = _restoredTransaction.value ?: return
        viewModelScope.launch {
            repo.restoreTransaction(snapshot)
            _restoredTransaction.value = null
            _message.value = tr("deletion_undone")
        }
    }

    fun createCategory(
        kind: TransactionKind,
        name: String,
        iconKey: String,
        isGroup: Boolean,
        parentId: Long?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                repo.createCategory(kind, name, iconKey, isGroup, parentId)
            }.onSuccess { onDone() }.onFailure { _message.value = tr(it.message ?: "save_error") }
        }
    }

    fun updateCategory(
        id: Long,
        kind: TransactionKind,
        name: String,
        iconKey: String,
        isGroup: Boolean,
        parentId: Long?,
        isArchived: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                repo.updateCategory(id, kind, name, iconKey, isGroup, parentId, isArchived)
            }.onSuccess { onDone() }.onFailure { _message.value = tr(it.message ?: "save_error") }
        }
    }

    fun deleteCategory(id: Long, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = repo.deleteCategory(id)
            result.onSuccess { _message.value = tr("deleted"); onDone(true) }
                .onFailure { _message.value = tr(it.message ?: "delete_failed"); onDone(false) }
        }
    }

    fun setArchived(id: Long, archived: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            repo.setCategoryArchived(id, archived)
            _message.value = tr(if (archived) "archive_set" else "archive_removed")
            onDone()
        }
    }

    fun exportBackup(uri: Uri, scope: BackupScope = BackupScope.ALL) {
        viewModelScope.launch {
            backupManager.exportTo(uri, scope)
                .onSuccess { _message.value = tr("backup_saved") }
                .onFailure { _message.value = tr(it.message ?: "backup_save_failed") }
        }
    }

    fun importBackup(uri: Uri, onDone: () -> Unit) {
        viewModelScope.launch {
            // Stop active collectors before closing the database.
            db.close()
            val result = runCatching {
                // Close Room before replacing the underlying file.
                AppDatabase.resetInstance()
                backupManager.importFrom(uri).getOrThrow()
            }
            result.onSuccess {
                AppDatabase.resetInstance()
                val app = getApplication<Application>()
                val intent = android.content.Intent(app, MainActivity::class.java).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                app.startActivity(intent)
                onDone()
            }.onFailure {
                AppDatabase.resetInstance()
                _message.value = tr(it.message ?: "backup_import_failed")
                onDone()
            }
        }
    }

    fun setLanguage(lang: AppLanguage) {
        prefs.edit().putString("lang", lang.code).apply()
        language.value = lang
    }

    fun t(key: String): String = L10n.get(key, language.value)

    fun tr(source: String): String = L10n.translate(source, language.value)

    fun consumeMessage() {
        _message.value = null
    }

    companion object {
        private const val KEY_SEEDED = "seeded"
    }
}
