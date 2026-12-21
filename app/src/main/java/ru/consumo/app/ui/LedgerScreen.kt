package ru.consumo.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.DateFmt
import ru.consumo.app.domain.model.Money
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.domain.model.TransactionView
import ru.consumo.app.ui.theme.ConsumoColors

@Composable
fun LedgerScreen(vm: AppViewModel) {
    val categories by vm.categoriesState.collectAsState()
    val transactions by vm.transactionsState.collectAsState()
    val filter by vm.ledgerFilterState.collectAsState()
    val groups = categories.filter { it.isGroup }

    var entryOpen by remember { mutableStateOf(false) }
    var entryKind by remember { mutableStateOf(TransactionKind.EXPENSE) }
    var editing by remember { mutableStateOf<TransactionView?>(null) }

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

    LazyColumn(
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
                    onSelect = { vm.setLedgerFilter(filter.copy(kind = it)) },
                    modifier = Modifier.weight(1f)
                )
                DropdownSelector(
                    selectedLabel = groups.firstOrNull { it.id == filter.groupId }?.let { it.iconKey + " " + it.name } ?: s("all_groups"),
                    options = listOf<Pair<Long?, String>>(null to s("all_groups")) + groups.map { it.id to (it.iconKey + " " + it.name) },
                    onSelect = { vm.setLedgerFilter(filter.copy(groupId = it)) },
                    modifier = Modifier.weight(1f)
                )
            }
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
        items(filtered, key = { it.id }) { tx ->
            TransactionRow(tx) {
                editing = tx
                entryKind = tx.kind
                entryOpen = true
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