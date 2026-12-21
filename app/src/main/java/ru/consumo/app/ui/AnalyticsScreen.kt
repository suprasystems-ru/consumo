package ru.consumo.app.ui

import android.app.DatePickerDialog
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.consumo.app.domain.model.AnalyticsNode
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.DateFmt
import ru.consumo.app.domain.model.Money
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.ui.theme.ConsumoColors
import java.util.Calendar

private data class FlatAnalyticsRow(val node: AnalyticsNode, val depth: Int)

@Composable
fun AnalyticsScreen(vm: AppViewModel) {
    val categories by vm.categoriesState.collectAsState()
    val summary by vm.analyticsState.collectAsState()
    val filter by vm.analyticsFilterState.collectAsState()
    var expanded by remember { mutableStateOf(setOf<Long>()) }
    var filterOpen by remember { mutableStateOf(false) }

    val rows = remember(summary.roots, expanded) {
        val list = ArrayList<FlatAnalyticsRow>()
        fun visit(nodes: List<AnalyticsNode>, depth: Int) {
            nodes.forEach { node ->
                list.add(FlatAnalyticsRow(node, depth))
                if (node.children.isNotEmpty() && node.id in expanded) visit(node.children, depth + 1)
            }
        }
        visit(summary.roots, 0)
        list
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindActionButton(s("incomes"), TransactionKind.INCOME, Modifier.weight(1f)) {
                vm.setAnalyticsFilter(filter.copy(kind = TransactionKind.INCOME, selectedIds = emptySet()))
            }
            KindActionButton(s("expenses"), TransactionKind.EXPENSE, Modifier.weight(1f)) {
                vm.setAnalyticsFilter(filter.copy(kind = TransactionKind.EXPENSE, selectedIds = emptySet()))
            }
        }

        OutlineButton(s("filters"), Modifier.fillMaxWidth()) { filterOpen = true }

        NixieReadout(
            label = if (filter.kind == TransactionKind.EXPENSE) s("total_expenses") else s("total_incomes"),
            value = Money.format(summary.totalMinor),
            accent = if (filter.kind == TransactionKind.EXPENSE) ConsumoColors.Nixie else ConsumoColors.Income
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(ConsumoColors.Panel, RoundedCornerShape(4.dp))
                .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                .padding(10.dp)
        ) {
            if (rows.isEmpty()) {
                Text(s("no_data"), color = ConsumoColors.TextSecondary, fontSize = 13.sp)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows, key = { it.node.id }) { row ->
                    AnalyticsRow(
                        row = row,
                        kind = filter.kind,
                        expanded = row.node.id in expanded,
                        onToggle = {
                            expanded = if (row.node.id in expanded) expanded - row.node.id else expanded + row.node.id
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }

    if (filterOpen) {
        AnalyticsFilterSheet(
            categories = categories,
            filter = filter,
            onDismiss = { filterOpen = false },
            onApply = {
                vm.setAnalyticsFilter(it)
                filterOpen = false
            }
        )
    }
}

@Composable
private fun AnalyticsRow(
    row: FlatAnalyticsRow,
    kind: TransactionKind,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val node = row.node
    val accent = if (kind == TransactionKind.EXPENSE) ConsumoColors.Nixie else ConsumoColors.Income
    val indent = (row.depth.coerceAtMost(6) * 14).dp
    val hasChildren = node.children.isNotEmpty()
    Column(modifier = Modifier.fillMaxWidth().padding(start = indent)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(if (row.depth == 0) ConsumoColors.ReadoutBackground else ConsumoColors.Panel)
                .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                .clickable(enabled = hasChildren) { onToggle() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (hasChildren) {
                    Text(
                        if (expanded) "▾" else "▸",
                        color = accent,
                        fontSize = 26.sp,
                        modifier = Modifier
                            .clickable { onToggle() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                } else if (row.depth > 0) {
                    Text("┃", color = accent.copy(alpha = 0.7f), fontSize = 12.sp)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                }
                Text(
                    node.iconKey + " " + node.name,
                    color = ConsumoColors.TextPrimary,
                    fontSize = if (row.depth == 0) 14.sp else 13.sp,
                    fontWeight = if (row.depth == 0) FontWeight.Bold else FontWeight.SemiBold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Money.format(node.amountMinor),
                    color = ConsumoColors.TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    String.format(java.util.Locale.getDefault(), "%.1f", node.share * 100) + "%",
                    color = ConsumoColors.TextSecondary,
                    fontSize = 10.sp
                )
            }
        }
        if (hasChildren && expanded) {
            Spacer(Modifier.height(6.dp))
            node.children.forEach { child ->
                // Children are rendered through the flattened list; this branch is unused.
            }
        }
    }
}

@Composable
private fun AnalyticsFilterSheet(
    categories: List<CategoryNode>,
    filter: AnalyticsFilter,
    onDismiss: () -> Unit,
    onApply: (AnalyticsFilter) -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(filter) }
    val kindCategories = remember(categories, draft.kind) {
        categories.filter { it.kind == draft.kind }
    }
    var expandedGroups by remember { mutableStateOf(setOf<Long>()) }

    fun pickDate(initial: Long, onPicked: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = initial }
        DatePickerDialog(
            context,
            { _, y, m, d -> cal.set(y, m, d, 0, 0, 0); onPicked(cal.timeInMillis) },
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    SheetDialog(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SheetHeader(s("filters"), onDismiss)

            LabeledBlock(s("period")) {
                DropdownSelector(
                    selectedLabel = when (draft.periodKey) {
                        PERIOD_TODAY -> s("today")
                        PERIOD_WEEK -> s("week")
                        PERIOD_MONTH -> s("month")
                        PERIOD_CUSTOM -> s("custom_period")
                        else -> s("all_time")
                    },
                    options = listOf(
                        PERIOD_ALL to s("all_time"),
                        PERIOD_TODAY to s("today"),
                        PERIOD_WEEK to s("week"),
                        PERIOD_MONTH to s("month"),
                        PERIOD_CUSTOM to s("custom_period")
                    ),
                    onSelect = { key ->
                        draft = if (key == PERIOD_CUSTOM) {
                            val now = System.currentTimeMillis()
                            draft.copy(periodKey = key, customFrom = now - 7L * 24 * 3600 * 1000, customTo = now)
                        } else {
                            draft.copy(periodKey = key, customFrom = null, customTo = null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (draft.periodKey == PERIOD_CUSTOM) {
                val from = draft.customFrom ?: System.currentTimeMillis()
                val to = draft.customTo ?: System.currentTimeMillis()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlineButton(DateFmt.date(from), Modifier.weight(1f)) {
                        pickDate(from) { picked -> draft = draft.copy(customFrom = picked) }
                    }
                    OutlineButton(DateFmt.date(to), Modifier.weight(1f)) {
                        pickDate(to) { picked ->
                            draft = draft.copy(customTo = picked + 24L * 3600 * 1000 - 1)
                        }
                    }
                }
            }

            LabeledBlock(s("groups_and_categories")) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
                        .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tree = buildFilterTree(kindCategories)
                    tree.forEach { root ->
                        FilterTreeRow(
                            node = root,
                            depth = 0,
                            selected = draft.selectedIds,
                            expanded = expandedGroups,
                            onToggleExpand = { id ->
                                expandedGroups = if (id in expandedGroups) expandedGroups - id else expandedGroups + id
                            },
                            onToggleCheck = { id, checked ->
                                draft = draft.copy(selectedIds = applyCheck(kindCategories, draft.selectedIds, id, checked))
                            }
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton(s("reset"), Modifier.weight(1f)) {
                    draft = draft.copy(selectedIds = emptySet(), periodKey = PERIOD_ALL, customFrom = null, customTo = null)
                }
                SignalButton(s("apply"), Modifier.weight(1f)) { onApply(draft) }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

private data class FilterTreeItem(
    val node: CategoryNode,
    val children: List<FilterTreeItem>
)

private fun buildFilterTree(nodes: List<CategoryNode>): List<FilterTreeItem> {
    val byParent = nodes.groupBy { it.parentId }
    fun build(parentId: Long?): List<FilterTreeItem> {
        return byParent[parentId].orEmpty()
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { FilterTreeItem(it, build(it.id)) }
    }
    return build(null)
}

private fun collectSubtreeIds(nodes: List<CategoryNode>, rootId: Long): Set<Long> {
    val result = HashSet<Long>()
    val queue = ArrayDeque<Long>()
    queue.add(rootId)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        nodes.filter { it.parentId == current }.forEach { child ->
            if (result.add(child.id)) queue.add(child.id)
        }
    }
    return result
}

private fun applyCheck(nodes: List<CategoryNode>, selected: Set<Long>, id: Long, checked: Boolean): Set<Long> {
    val subtree = collectSubtreeIds(nodes, id) + id
    return if (checked) selected + subtree else selected - subtree
}

@Composable
private fun FilterTreeRow(
    node: FilterTreeItem,
    depth: Int,
    selected: Set<Long>,
    expanded: Set<Long>,
    onToggleExpand: (Long) -> Unit,
    onToggleCheck: (Long, Boolean) -> Unit
) {
    val checked = node.node.id in selected
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (depth * 14).dp)
                .clickable { onToggleCheck(node.node.id, !checked) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (node.children.isNotEmpty()) {
                Text(
                    if (node.node.id in expanded) "▾" else "▸",
                    color = ConsumoColors.Nixie,
                    fontSize = 24.sp,
                    modifier = Modifier
                        .clickable { onToggleExpand(node.node.id) }
                        .padding(start = 8.dp, end = 10.dp, top = 2.dp, bottom = 2.dp)
                )
            } else {
                Spacer(Modifier.padding(start = 8.dp, end = 10.dp))
            }
            Text(
                if (checked) "☑" else "☐",
                color = if (checked) ConsumoColors.Signal else ConsumoColors.TextSecondary,
                fontSize = 24.sp
            )
            Spacer(Modifier.padding(horizontal = 3.dp))
            Text(
                node.node.iconKey + " " + node.node.name,
                color = ConsumoColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f)
            )
            if (node.children.isNotEmpty()) {
                Badge(s("group_badge"))
            }
        }
        if (node.node.id in expanded) {
            node.children.forEach { child ->
                FilterTreeRow(
                    node = child,
                    depth = depth + 1,
                    selected = selected,
                    expanded = expanded,
                    onToggleExpand = onToggleExpand,
                    onToggleCheck = onToggleCheck
                )
            }
        }
    }
}