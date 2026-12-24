package ru.consumo.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.consumo.app.domain.model.DateFmt
import ru.consumo.app.domain.model.Money
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.domain.model.TransactionView
import ru.consumo.app.ui.theme.ConsumoColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Number of transactions rendered on one journal page. */
const val LEDGER_PAGE_SIZE = 100

data class LedgerPage<T>(
    val items: List<T>,
    val page: Int,
    val pageCount: Int
)

sealed interface LedgerRow {
    data class DateHeader(val dayKey: String, val label: String) : LedgerRow
    data class Entry(val tx: TransactionView) : LedgerRow
}

/** Slices [items] into pages of [pageSize] and clamps [page] into the valid range. */
fun <T> pageSlice(items: List<T>, page: Int, pageSize: Int = LEDGER_PAGE_SIZE): LedgerPage<T> {
    val pageCount = if (items.isEmpty()) 1 else (items.size + pageSize - 1) / pageSize
    val safePage = page.coerceIn(0, pageCount - 1)
    val from = safePage * pageSize
    val to = minOf(items.size, from + pageSize)
    return LedgerPage(if (from >= items.size) emptyList() else items.subList(from, to), safePage, pageCount)
}

/** Inserts a date divider before the first transaction of every calendar day. */
fun buildLedgerRows(
    transactions: List<TransactionView>,
    nowMillis: Long,
    todayLabel: String,
    yesterdayLabel: String
): List<LedgerRow> {
    val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val todayKey = keyFormat.format(Date(nowMillis))
    val yesterdayKey = keyFormat.format(Date(nowMillis - 24L * 60 * 60 * 1000))
    val rows = ArrayList<LedgerRow>(transactions.size + 4)
    var lastKey: String? = null
    for (tx in transactions) {
        val key = keyFormat.format(Date(tx.occurredAt))
        if (key != lastKey) {
            val label = when (key) {
                todayKey -> todayLabel
                yesterdayKey -> yesterdayLabel
                else -> DateFmt.date(tx.occurredAt)
            }
            rows.add(LedgerRow.DateHeader(key, label))
            lastKey = key
        }
        rows.add(LedgerRow.Entry(tx))
    }
    return rows
}

@Composable
fun LedgerScreen(vm: AppViewModel) {
    val categories by vm.categoriesState.collectAsState()
    val transactions by vm.transactionsState.collectAsState()
    val filter by vm.ledgerFilterState.collectAsState()
    val groups = categories.filter { it.isGroup }

    var entryOpen by remember { mutableStateOf(false) }
    var entryKind by remember { mutableStateOf(TransactionKind.EXPENSE) }
    var editing by remember { mutableStateOf<TransactionView?>(null) }
    var page by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()

    val filtered = remember(transactions, filter, categories) {
        transactions.filter { tx ->
            if (filter.kind != null && tx.kind != filter.kind) return@filter false
            if (filter.groupId != null) {
                val snapshotMatch = tx.groupTrail.any { it.id == filter.groupId }
                val ancestors = HashSet<Long>()
                var parent = categories.firstOrNull { it.id == tx.categoryId }?.parentId
                var guard = 0
                while (parent != null && guard < 64) {
                    ancestors.add(parent)
                    parent = categories.firstOrNull { it.id == parent }?.parentId
                    guard++
                }
                if (filter.groupId !in ancestors && !snapshotMatch) return@filter false
            }
            true
        }
    }
    val balance = transactions.sumOf { if (it.kind == TransactionKind.INCOME) it.amountMinor else -it.amountMinor }
    val pageData = remember(filtered, page) { pageSlice(filtered, page) }
    val todayLabel = s("today")
    val yesterdayLabel = s("yesterday")
    val rows = remember(pageData.items, todayLabel, yesterdayLabel) {
        buildLedgerRows(pageData.items, System.currentTimeMillis(), todayLabel, yesterdayLabel)
    }

    // Keep the current page valid when filters or transactions change.
    LaunchedEffect(pageData.page) {
        if (pageData.page != page) page = pageData.page
    }
    // Each page switch starts at the top of the list.
    LaunchedEffect(pageData.page) { listState.scrollToItem(0) }

    fun goToPage(target: Int) {
        page = target.coerceIn(0, pageData.pageCount - 1)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            NixieReadout(s("balance"), Money.format(balance))
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KindActionButton(s("btn_income"), TransactionKind.INCOME, Modifier.weight(1f)) {
                    entryKind = TransactionKind.INCOME
                    editing = null
                    entryOpen = true
                }
                KindActionButton(s("btn_expense"), TransactionKind.EXPENSE, Modifier.weight(1f)) {
                    entryKind = TransactionKind.EXPENSE
                    editing = null
                    entryOpen = true
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownSelector(
                    selectedLabel = when (filter.kind) {
                        null -> s("all_operations")
                        TransactionKind.EXPENSE -> s("expenses")
                        TransactionKind.INCOME -> s("incomes")
                    },
                    options = listOf(
                        null to s("all_operations"),
                        TransactionKind.EXPENSE to s("expenses"),
                        TransactionKind.INCOME to s("incomes")
                    ),
                    onSelect = {
                        vm.setLedgerFilter(filter.copy(kind = it))
                        page = 0
                    },
                    modifier = Modifier.weight(1f)
                )
                DropdownSelector(
                    selectedLabel = groups.firstOrNull { it.id == filter.groupId }?.let { it.iconKey + " " + it.name } ?: s("all_groups"),
                    options = listOf<Pair<Long?, String>>(null to s("all_groups")) + groups.map { it.id to (it.iconKey + " " + it.name) },
                    onSelect = {
                        vm.setLedgerFilter(filter.copy(groupId = it))
                        page = 0
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            LedgerPager(
                page = pageData.page,
                pageCount = pageData.pageCount,
                onPrev = { goToPage(pageData.page - 1) },
                onNext = { goToPage(pageData.page + 1) }
            )
        }
        if (filtered.isEmpty()) {
            item {
                Text(
                    s("no_records"),
                    color = ConsumoColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ConsumoColors.Panel, RoundedCornerShape(4.dp))
                        .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                        .padding(14.dp)
                )
            }
        }
        items(
            rows,
            key = { row ->
                when (row) {
                    is LedgerRow.DateHeader -> "header:" + row.dayKey
                    is LedgerRow.Entry -> "tx:" + row.tx.id
                }
            }
        ) { row ->
            when (row) {
                is LedgerRow.DateHeader -> DateDivider(row.label)
                is LedgerRow.Entry -> TransactionRow(row.tx) {
                    editing = row.tx
                    entryKind = row.tx.kind
                    entryOpen = true
                }
            }
        }
        if (rows.isNotEmpty()) {
            item {
                LedgerPager(
                    page = pageData.page,
                    pageCount = pageData.pageCount,
                    onPrev = { goToPage(pageData.page - 1) },
                    onNext = { goToPage(pageData.page + 1) }
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (entryOpen) {
        val currentEditing = editing
        EntrySheet(
            allCategories = categories,
            editing = currentEditing,
            initialKind = entryKind,
            onDismiss = { entryOpen = false; editing = null },
            onSave = { kind, amountMinor, categoryId, occurredAt, note ->
                if (currentEditing == null) {
                    vm.createTransaction(kind, amountMinor, categoryId, occurredAt, note) { entryOpen = false }
                } else {
                    vm.updateTransaction(currentEditing.id, kind, amountMinor, categoryId, occurredAt, note) { entryOpen = false; editing = null }
                }
            },
            onDelete = currentEditing?.let {
                {
                    vm.deleteTransaction(it.id) { entryOpen = false; editing = null }
                }
            },
            groupTrail = { vm.groupTrail(it) }
        )
    }
}

/** Messenger-style date divider: a horizontal line with the date label in the middle. */
@Composable
private fun DateDivider(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(ConsumoColors.Border)
        )
        Text(
            label,
            color = ConsumoColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(ConsumoColors.Border)
        )
    }
}

@Composable
private fun LedgerPager(page: Int, pageCount: Int, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PagerButton("‹ " + s("page_prev"), enabled = page > 0, modifier = Modifier.weight(1f), onClick = onPrev)
        Text(
            s("page_of")
                .replace("{n}", (page + 1).toString())
                .replace("{total}", pageCount.toString()),
            color = ConsumoColors.TextSecondary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
        PagerButton(s("page_next") + " ›", enabled = page < pageCount - 1, modifier = Modifier.weight(1f), onClick = onNext)
    }
}

@Composable
private fun PagerButton(text: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val border = if (enabled) ConsumoColors.Signal else ConsumoColors.Border
    val content = if (enabled) ConsumoColors.TextPrimary else ConsumoColors.TextSecondary
    Box(
        modifier = modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
            .border(1.dp, border, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text.uppercase(), color = content, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
    }
}

@Composable
private fun TransactionRow(tx: TransactionView, onClick: () -> Unit) {
    val amountColor = if (tx.kind == TransactionKind.EXPENSE) ConsumoColors.Expense else ConsumoColors.Income
    val trail = tx.groupTrail.joinToString(" / ") { it.iconKey + " " + it.name }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ConsumoColors.Panel, RoundedCornerShape(4.dp))
            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                tx.categoryIcon + " " + tx.categoryName,
                color = ConsumoColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                (if (trail.isNotBlank()) trail + " · " else "") + DateFmt.dateTime(tx.occurredAt) + (tx.note?.let { " · " + it } ?: ""),
                color = ConsumoColors.TextSecondary,
                fontSize = 11.sp
            )
        }
        Text(
            Money.formatSigned(tx.kind, tx.amountMinor),
            color = amountColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
