package ru.consumo.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.DateFmt
import ru.consumo.app.domain.model.Money
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.domain.model.TransactionView
import ru.consumo.app.ui.theme.ConsumoColors
import java.util.Calendar

/** Category grid: 6 columns, 3 visible rows; the rest is reachable with the inner vertical scroll. */
private const val CATEGORY_GRID_COLUMNS = 6
private const val CATEGORY_GRID_VISIBLE_ROWS = 3
private val CategoryTileHeight = 58.dp
private val CategoryGridSpacing = 6.dp

@Composable
fun EntrySheet(
    allCategories: List<CategoryNode>,
    editing: TransactionView?,
    initialKind: TransactionKind,
    onDismiss: () -> Unit,
    onSave: (kind: TransactionKind, amountMinor: Long, categoryId: Long, occurredAt: Long, note: String?) -> Unit,
    onDelete: (() -> Unit)? = null,
    groupTrail: (Long) -> List<CategoryNode>
) {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(editing?.kind ?: initialKind) }
    var amountText by remember { mutableStateOf(editing?.let { Money.format(it.amountMinor) } ?: "") }
    var selectedCategoryId by remember { mutableStateOf(editing?.categoryId) }
    var occurredAt by remember { mutableStateOf(editing?.occurredAt ?: System.currentTimeMillis()) }
    var note by remember { mutableStateOf(editing?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var showAllCategories by remember { mutableStateOf(false) }

    val errorAmount = s("enter_amount_positive")
    val errorCategory = s("select_category")
    val grid = gridCategories(allCategories, kind)
    val leaf = leafCategoriesFrom(allCategories, kind)
    // Keep a sensible default category when creating, without mutating state during composition.
    val effectiveSelectedId = selectedCategoryId ?: if (editing == null) grid.firstOrNull()?.id else null
    val selectedNode = allCategories.firstOrNull { it.id == effectiveSelectedId }

    fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = occurredAt }
        DatePickerDialog(
            context,
            { _, year, month, day -> cal.set(year, month, day) },
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            setOnDismissListener {
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        cal.set(Calendar.HOUR_OF_DAY, hour)
                        cal.set(Calendar.MINUTE, minute)
                        occurredAt = cal.timeInMillis
                    },
                    cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true
                ).show()
            }
        }.show()
    }

    SheetDialog(onDismiss = onDismiss, expandedHeight = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SheetHeader(
                title = when {
                    editing != null -> s("edit_entry")
                    kind == TransactionKind.INCOME -> s("new_income")
                    else -> s("new_expense")
                },
                onClose = onDismiss
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KindActionButton(s("btn_income"), TransactionKind.INCOME, Modifier.weight(1f)) {
                    kind = TransactionKind.INCOME
                    if (editing == null) selectedCategoryId = gridCategories(allCategories, TransactionKind.INCOME).firstOrNull()?.id
                }
                KindActionButton(s("btn_expense"), TransactionKind.EXPENSE, Modifier.weight(1f)) {
                    kind = TransactionKind.EXPENSE
                    if (editing == null) selectedCategoryId = gridCategories(allCategories, TransactionKind.EXPENSE).firstOrNull()?.id
                }
            }

            AmountReadoutField(
                value = amountText,
                onValueChange = { amountText = it },
                label = s("amount"),
                placeholder = "0.00",
                modifier = Modifier.fillMaxWidth(),
                requestFocusOnStart = editing == null
            )

            Column(Modifier.fillMaxWidth()) {
                Text(
                    s("category") + ": " + (selectedNode?.let { it.iconKey + " " + it.name } ?: "—"),
                    color = ConsumoColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                CategoryGrid(
                    categories = grid,
                    selectedId = effectiveSelectedId,
                    onPick = { selectedCategoryId = it.id },
                    onAll = { showAllCategories = true }
                )
            }

            LabeledBlock(s("date_time")) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
                        .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                        .clickable { openDatePicker() }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Text(DateFmt.dateTime(occurredAt), color = ConsumoColors.TextPrimary, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                }
            }

            LabeledBlock(s("comment")) {
                ConsumoTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = s("optional"),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (error != null) {
                Text(error ?: "", color = ConsumoColors.Expense, fontSize = 12.sp)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SignalButton(s("save"), Modifier.weight(1f)) {
                    val minor = Money.parseToMinor(amountText)
                    if (minor == null) {
                        error = errorAmount
                    } else if (effectiveSelectedId == null) {
                        error = errorCategory
                    } else {
                        onSave(kind, minor, effectiveSelectedId, occurredAt, note.ifBlank { null })
                    }
                }
                if (editing != null && onDelete != null) {
                    OutlineButton(
                        text = s("delete"),
                        modifier = Modifier.width(110.dp),
                        borderColor = ConsumoColors.Expense,
                        contentColor = ConsumoColors.Expense
                    ) { onDelete() }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    if (showAllCategories) {
        AllCategoriesDialog(
            categories = leaf,
            groupTrail = groupTrail,
            onDismiss = { showAllCategories = false },
            onPick = {
                selectedCategoryId = it.id
                showAllCategories = false
            }
        )
    }
}

/** 3×6 button grid: the first cell is the «Все» button, the rest are categories by usage frequency. */
@Composable
private fun CategoryGrid(
    categories: List<CategoryNode>,
    selectedId: Long?,
    onPick: (CategoryNode) -> Unit,
    onAll: () -> Unit
) {
    val cellHeight = CategoryTileHeight * CATEGORY_GRID_VISIBLE_ROWS + CategoryGridSpacing * (CATEGORY_GRID_VISIBLE_ROWS - 1)
    LazyVerticalGrid(
        columns = GridCells.Fixed(CATEGORY_GRID_COLUMNS),
        modifier = Modifier
            .fillMaxWidth()
            .height(cellHeight)
            .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(CategoryGridSpacing),
        horizontalArrangement = Arrangement.spacedBy(CategoryGridSpacing)
    ) {
        item(key = "all") {
            CategoryTile(icon = "•••", label = s("all_tile"), selected = false) { onAll() }
        }
        itemsIndexed(categories, key = { _, node -> node.id }) { _, node ->
            CategoryTile(
                icon = node.iconKey,
                label = node.name,
                selected = node.id == selectedId
            ) { onPick(node) }
        }
    }
}

@Composable
private fun CategoryTile(icon: String, label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .height(CategoryTileHeight)
            .clip(RoundedCornerShape(4.dp))
            .background(ConsumoColors.ReadoutBackground)
            .border(1.dp, if (selected) ConsumoColors.Nixie else ConsumoColors.Border, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(icon, fontSize = 18.sp)
        Text(
            label,
            color = ConsumoColors.TextPrimary,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AllCategoriesDialog(
    categories: List<CategoryNode>,
    groupTrail: (Long) -> List<CategoryNode>,
    onDismiss: () -> Unit,
    onPick: (CategoryNode) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = categories.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ConsumoColors.Elevated, RoundedCornerShape(4.dp))
                .border(1.dp, ConsumoColors.Signal, RoundedCornerShape(4.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SheetHeader(s("all_categories"), onDismiss)
            ConsumoTextField(query, { query = it }, s("search_category"), Modifier.fillMaxWidth())
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filtered.isEmpty()) {
                    Text(s("nothing_found"), color = ConsumoColors.TextSecondary, fontSize = 13.sp)
                }
                filtered.forEach { cat ->
                    val trail = groupTrail(cat.id).joinToString(" / ") { it.iconKey + " " + it.name }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ConsumoColors.Panel, RoundedCornerShape(4.dp))
                            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                            .clickable { onPick(cat) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(cat.iconKey + " " + cat.name, color = ConsumoColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(trail.ifBlank { s("no_group") }, color = ConsumoColors.TextSecondary, fontSize = 11.sp)
                        }
                        Badge(s("choose"))
                    }
                }
            }
        }
    }
}

/** Selectable leaf categories of one kind, most used first. */
fun gridCategories(all: List<CategoryNode>, kind: TransactionKind): List<CategoryNode> {
    val parentIds = all.mapNotNull { it.parentId }.toSet()
    return all.filter { it.kind == kind && !it.isGroup && !it.isArchived && it.id !in parentIds }
        .sortedWith(compareByDescending<CategoryNode> { it.usageCount }.thenBy { it.name })
}

private fun leafCategoriesFrom(all: List<CategoryNode>, kind: TransactionKind): List<CategoryNode> {
    val parentIds = all.mapNotNull { it.parentId }.toSet()
    return all.filter { it.kind == kind && !it.isGroup && !it.isArchived && it.id !in parentIds }
        .sortedBy { it.name }
}