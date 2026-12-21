package ru.consumo.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.consumo.app.domain.model.CategoryNode
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.ui.theme.ConsumoColors

@Composable
fun CategoriesScreen(vm: AppViewModel) {
    val categories by vm.categoriesState.collectAsState()
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CategoryNode?>(null) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.sqlite3")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingImport = uri
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(s("tap_to_edit"), color = ConsumoColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            SignalButton(s("add")) {
                editing = null
                editorOpen = true
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton(s("export_backup"), Modifier.weight(1f)) {
                exportLauncher.launch("consumo-backup-" + System.currentTimeMillis() + ".sqlite")
            }
            OutlineButton(s("import_backup"), Modifier.weight(1f)) {
                importLauncher.launch(arrayOf("*/*"))
            }
        }
        val ordered = buildTreeOrder(categories)
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ordered, key = { it.id }) { node ->
                CategoryTreeRow(node) {
                    editing = node
                    editorOpen = true
                }
            }
        }
    }

    if (editorOpen) {
        CategoryEditorSheet(
            all = categories,
            editing = editing,
            onDismiss = { editorOpen = false; editing = null },
            onSave = { kind, name, icon, isGroup, parentId, archived ->
                val current = editing
                if (current == null) {
                    vm.createCategory(kind, name, icon, isGroup, parentId) { editorOpen = false }
                } else {
                    vm.updateCategory(current.id, kind, name, icon, isGroup, parentId, archived) { editorOpen = false; editing = null }
                }
            },
            onDelete = { id ->
                vm.deleteCategory(id) { ok -> if (ok) { editorOpen = false; editing = null } }
            },
            onArchive = { id, archived ->
                vm.setArchived(id, archived) { editorOpen = false; editing = null }
            }
        )
    }

    if (pendingImport != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = ConsumoColors.Elevated,
            title = { Text(s("import_title"), color = ConsumoColors.TextPrimary) },
            text = { Text(s("import_text"), color = ConsumoColors.TextSecondary) },
            confirmButton = {
                OutlineButton(s("replace"), borderColor = ConsumoColors.Signal, contentColor = ConsumoColors.Signal) {
                    val uri = pendingImport
                    pendingImport = null
                    if (uri != null) vm.importBackup(uri) {}
                }
            },
            dismissButton = {
                OutlineButton(s("cancel")) { pendingImport = null }
            }
        )
    }
}

private fun buildTreeOrder(nodes: List<CategoryNode>): List<CategoryNode> {
    val childrenByParent = nodes.groupBy { it.parentId }
    val result = ArrayList<CategoryNode>()
    fun visit(parentId: Long?, depth: Int) {
        childrenByParent[parentId].orEmpty()
            .sortedWith(compareBy({ it.kind.ordinal }, { it.sortOrder }, { it.id }))
            .forEach { node ->
                result.add(node.copy(depth = depth))
                visit(node.id, depth + 1)
            }
    }
    visit(null, 0)
    return result
}

@Composable
private fun CategoryTreeRow(node: CategoryNode, onClick: () -> Unit) {
    val indent = (node.depth.coerceAtMost(4) * 18).dp
    val accent = when {
        node.depth == 0 -> ConsumoColors.Border
        node.depth == 1 -> ConsumoColors.Nixie
        else -> ConsumoColors.Signal
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent)
            .clip(RoundedCornerShape(4.dp))
            .background(if (node.isArchived) ConsumoColors.Canvas else ConsumoColors.Panel)
            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            if (node.depth > 0) {
                Text("┃", color = accent, fontSize = 14.sp)
                Spacer(Modifier.padding(horizontal = 4.dp))
            }
            Text(
                node.iconKey + " " + node.name + if (node.isArchived) s("archived_suffix") else "",
                color = if (node.isArchived) ConsumoColors.TextSecondary else ConsumoColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.padding(horizontal = 4.dp))
        }
        // Kind badge sits under the group/category badge, so long names only make the row taller.
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Badge(if (node.isGroup) s("badge_group") else s("category"), active = !node.isGroup)
            if (node.kind == TransactionKind.EXPENSE) {
                Badge(s("badge_expense"), tint = ConsumoColors.Expense)
            } else {
                Badge(s("badge_income"), tint = ConsumoColors.Income)
            }
        }
    }
}

@Composable
private fun CategoryEditorSheet(
    all: List<CategoryNode>,
    editing: CategoryNode?,
    onDismiss: () -> Unit,
    onSave: (TransactionKind, String, String, Boolean, Long?, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onArchive: (Long, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var kind by remember { mutableStateOf(editing?.kind ?: TransactionKind.EXPENSE) }
    var isGroup by remember { mutableStateOf(editing?.isGroup ?: false) }
    var parentId by remember { mutableStateOf(editing?.parentId) }
    var icon by remember { mutableStateOf(editing?.iconKey ?: "🛒") }
    var error by remember { mutableStateOf<String?>(null) }
    val enterName = s("enter_name")

    val forbidden = remember(editing, all) {
        if (editing == null) emptySet() else descendantsOf(all, editing.id) + editing.id
    }
    val parentOptions = all.filter { it.kind == kind && it.id !in forbidden }
        .sortedWith(compareBy({ if (it.isGroup) 0 else 1 }, { it.name }))

    SheetDialog(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SheetHeader(if (editing == null) s("new_cat_group") else s("edit"), onDismiss)

            LabeledBlock(s("name")) {
                ConsumoTextField(name, { name = it }, s("name_hint"), Modifier.fillMaxWidth())
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledBlock(s("direction"), Modifier.weight(1f)) {
                    DropdownSelector(
                        selectedLabel = if (kind == TransactionKind.EXPENSE) s("badge_expense") else s("badge_income"),
                        options = listOf(TransactionKind.EXPENSE to s("badge_expense"), TransactionKind.INCOME to s("badge_income")),
                        onSelect = {
                            kind = it
                            if (parentId != null && all.firstOrNull { c -> c.id == parentId }?.kind != it) parentId = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                LabeledBlock(s("kind"), Modifier.weight(1f)) {
                    DropdownSelector(
                        selectedLabel = if (isGroup) s("badge_group") else s("category"),
                        options = listOf(false to s("category"), true to s("badge_group")),
                        onSelect = { isGroup = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            LabeledBlock(s("owner_group")) {
                DropdownSelector(
                    selectedLabel = all.firstOrNull { it.id == parentId }?.let { it.iconKey + " " + it.name } ?: s("no_group"),
                    options = listOf<Pair<Long?, String>>(null to s("no_group")) + parentOptions.map {
                        it.id to ((if (it.isGroup) "" else "▸ ") + it.iconKey + " " + it.name)
                    },
                    onSelect = { parentId = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            LabeledBlock(s("icon")) {
                EmojiPicker(selected = icon, onSelect = { icon = it })
            }

            if (error != null) Text(error ?: "", color = ConsumoColors.Expense, fontSize = 12.sp)

            SignalButton(s("save"), Modifier.fillMaxWidth()) {
                if (name.trim().isEmpty()) error = enterName else onSave(kind, name, icon, isGroup, parentId, editing?.isArchived ?: false)
            }

            if (editing != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlineButton(
                        if (editing.isArchived) s("unarchive") else s("archive"),
                        Modifier.weight(1f)
                    ) { onArchive(editing.id, !editing.isArchived) }
                    OutlineButton(
                        s("delete"),
                        Modifier.weight(1f),
                        borderColor = ConsumoColors.Expense,
                        contentColor = ConsumoColors.Expense
                    ) { onDelete(editing.id) }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private fun descendantsOf(all: List<CategoryNode>, rootId: Long): Set<Long> {
    val result = HashSet<Long>()
    val queue = ArrayDeque<Long>()
    queue.add(rootId)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        all.filter { it.parentId == current }.forEach { child ->
            if (result.add(child.id)) queue.add(child.id)
        }
    }
    return result
}