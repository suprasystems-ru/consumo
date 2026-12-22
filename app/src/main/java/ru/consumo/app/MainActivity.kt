package ru.consumo.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.consumo.app.domain.model.TransactionKind
import ru.consumo.app.data.repo.BackupScope
import ru.consumo.app.ui.AnalyticsScreen
import ru.consumo.app.ui.AppViewModel
import ru.consumo.app.ui.CategoriesScreen
import ru.consumo.app.ui.CloseIconButton
import ru.consumo.app.ui.EntrySheet
import ru.consumo.app.ui.LedgerScreen
import ru.consumo.app.ui.theme.ConsumoColors
import ru.consumo.app.ui.theme.ConsumoTheme
import ru.consumo.app.widget.QuickAddWidgetReceiver
import ru.consumo.app.ui.AppLanguage
import ru.consumo.app.ui.LocalLang
import ru.consumo.app.ui.L10n
import ru.consumo.app.ui.LabeledBlock
import ru.consumo.app.ui.OutlineButton
import ru.consumo.app.ui.SheetDialog
import ru.consumo.app.ui.SheetHeader
import ru.consumo.app.ui.SignalButton
import ru.consumo.app.updater.UpdateInstaller
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import ru.consumo.app.ui.s

class ConsumoApp : Application()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val initialKind = intent.getStringExtra(EXTRA_INITIAL_KIND)
        val editingId = intent.getLongExtra(EXTRA_TRANSACTION_ID, -1L).takeIf { it > 0 }
        setContent {
            ConsumoTheme {
                ConsumoRoot(initialKind, editingId)
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_KIND = "EXTRA_INITIAL_KIND"
        const val EXTRA_TRANSACTION_ID = "EXTRA_TRANSACTION_ID"
        const val ACTION_QUICK_ADD = "ru.consumo.app.action.ACTION_QUICK_ADD"
    }
}

@Composable
private fun ConsumoRoot(initialKind: String?, editingId: Long?) {
    val vm: AppViewModel = viewModel()
    val lang by vm.languageState.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var drawerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var updaterOpen by remember { mutableStateOf(false) }
    var backupOpen by remember { mutableStateOf(false) }
    var quickAddOpen by remember { mutableStateOf(initialKind != null || editingId != null) }
    val transactions by vm.transactionsState.collectAsState()
    val categories by vm.categoriesState.collectAsState()
    val message by vm.messages.collectAsState()
    val snackbarHost = remember { SnackbarHostState() }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(message) {
        val msg = message ?: return@LaunchedEffect
        if (msg.startsWith(L10n.get("record_deleted", lang))) {
            val result = snackbarHost.showSnackbar(msg, actionLabel = L10n.get("undo", lang), duration = androidx.compose.material3.SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) vm.undoDelete()
        } else {
            snackbarHost.showSnackbar(msg)
        }
        vm.consumeMessage()
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalLang provides lang) {
    Scaffold(
        containerColor = ConsumoColors.Canvas,
        snackbarHost = {
            SnackbarHost(snackbarHost) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ConsumoColors.Elevated,
                    contentColor = ConsumoColors.TextPrimary,
                    actionColor = ConsumoColors.Nixie
                )
            }
        }
    ) { padding ->
        // The drawer lives inside the padded content area, so it never overlaps
        // the system status bar / notification shade.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                AppBar(onMenu = { drawerOpen = true })
                Tabs(selected = tab, onSelect = { tab = it })
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        0 -> LedgerScreen(vm)
                        1 -> CategoriesScreen(vm)
                        else -> AnalyticsScreen(vm)
                    }
                }
            }
            ConsumoDrawer(
                open = drawerOpen,
                onDismiss = { drawerOpen = false },
                onSettings = { drawerOpen = false; settingsOpen = true },
                onBackup = { drawerOpen = false; backupOpen = true },
                onCheckUpdates = { drawerOpen = false; updaterOpen = true },
                onStar = { drawerOpen = false; starGithub(ctx) }
            )
        }
    }
        if (settingsOpen) {
            SettingsModal(vm, onDismiss = { settingsOpen = false })
        }
        if (updaterOpen) {
            UpdateModal(vm, onDismiss = { updaterOpen = false })
        }
        if (backupOpen) {
            BackupModal(vm, onDismiss = { backupOpen = false })
        }
    }

    if (quickAddOpen) {
        val editing = editingId?.let { id -> transactions.firstOrNull { it.id == id } }
        EntrySheet(
            allCategories = categories,
            editing = editing,
            initialKind = when (initialKind) {
                "INCOME" -> TransactionKind.INCOME
                else -> editing?.kind ?: TransactionKind.EXPENSE
            },
            onDismiss = { quickAddOpen = false },
            onSave = { kind, amountMinor, categoryId, occurredAt, note ->
                if (editing == null) {
                    vm.createTransaction(kind, amountMinor, categoryId, occurredAt, note) { quickAddOpen = false }
                } else {
                    vm.updateTransaction(editing.id, kind, amountMinor, categoryId, occurredAt, note) { quickAddOpen = false }
                }
            },
            groupTrail = { vm.groupTrail(it) }
        )
    }
}

@Composable
private fun AppBar(onMenu: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(ConsumoColors.Panel)
            .border(1.dp, ConsumoColors.Border)
    ) {
        Image(
            painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_consumo_logo),
            contentDescription = "CONSUMO",
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .aspectRatio(1f)
        )
        Image(
            painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_consumo_head),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .padding(vertical = 9.dp)
                .aspectRatio(1024f / 167f)
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .aspectRatio(1f)
                .clickable { onMenu() },
            contentAlignment = Alignment.Center
        ) {
            Text("☰", color = ConsumoColors.Nixie, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Tabs(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf(s("tab_ledger"), s("tab_categories"), s("tab_analytics"))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ConsumoColors.Panel)
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(index) }
                    .background(ConsumoColors.Panel)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        label.uppercase(),
                        color = if (active) ConsumoColors.Nixie else ConsumoColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .fillMaxWidth(0.6f)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (active) ConsumoColors.Signal else Color.Transparent)
                            .padding(vertical = 1.dp)
                    )
                }
            }
        }
    }
}

private fun starGithub(ctx: android.content.Context) {
    runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/suprasystems-ru/consumo")))
    }
}

@Composable
private fun ConsumoDrawer(
    open: Boolean,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onBackup: () -> Unit,
    onCheckUpdates: () -> Unit,
    onStar: () -> Unit
) {
    if (!open) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onDismiss() }
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.78f)
                .background(ConsumoColors.Elevated)
                .border(1.dp, ConsumoColors.Signal)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(s("menu").uppercase(), color = ConsumoColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp)
                CloseIconButton(onClick = { onDismiss() })
            }
            DrawerItem(s("settings")) { onSettings() }
            DrawerItem(s("backup")) { onBackup() }
            DrawerItem(s("check_updates")) { onCheckUpdates() }
            DrawerItem(s("star_github")) { onStar() }
        }
    }
}

@Composable
private fun DrawerItem(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = ConsumoColors.TextPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .background(ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
            .border(1.dp, ConsumoColors.Border, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 14.dp)
    )
}

@Composable
private fun SettingsModal(vm: AppViewModel, onDismiss: () -> Unit) {
    val lang by vm.languageState.collectAsState()
    SheetDialog(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetHeader(s("settings"), onDismiss)
            LabeledBlock(s("language")) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppLanguage.entries.forEach { item ->
                        val active = item == lang
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (active) Color(0x29E85D2A) else ConsumoColors.ReadoutBackground, RoundedCornerShape(4.dp))
                                .border(1.dp, if (active) ConsumoColors.Signal else ConsumoColors.Border, RoundedCornerShape(4.dp))
                                .clickable { vm.setLanguage(item) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (active) "◉ " else "○ ", color = if (active) ConsumoColors.Nixie else ConsumoColors.TextSecondary, fontSize = 13.sp)
                            Text(item.label, color = ConsumoColors.TextPrimary, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupModal(vm: AppViewModel, onDismiss: () -> Unit) {
    var scope by remember { mutableStateOf(BackupScope.ALL) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.sqlite3")
    ) { uri ->
        if (uri != null) vm.exportBackup(uri, scope)
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingImport = uri
    }
    SheetDialog(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetHeader(s("backup"), onDismiss)
            LabeledBlock(s("backup_what")) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val options = listOf(
                        BackupScope.CATEGORIES to s("backup_categories"),
                        BackupScope.JOURNAL to s("backup_journal"),
                        BackupScope.ALL to s("backup_all")
                    )
                    options.forEach { (item, label) ->
                        val active = item == scope
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (active) Color(0x29E85D2A) else ConsumoColors.ReadoutBackground,
                                    RoundedCornerShape(4.dp)
                                )
                                .border(
                                    1.dp,
                                    if (active) ConsumoColors.Signal else ConsumoColors.Border,
                                    RoundedCornerShape(4.dp)
                                )
                                .clickable { scope = item }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (active) "◉ " else "○ ",
                                color = if (active) ConsumoColors.Nixie else ConsumoColors.TextSecondary,
                                fontSize = 13.sp
                            )
                            Text(
                                label,
                                color = ConsumoColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
            SignalButton(s("export_backup"), Modifier.fillMaxWidth()) {
                val fileName = "consumo-backup" + scope.fileNamePart + "-" + System.currentTimeMillis() + ".sqlite"
                exportLauncher.launch(fileName)
            }
            OutlineButton(s("import_backup"), Modifier.fillMaxWidth()) {
                importLauncher.launch(arrayOf("*/*"))
            }
        }
    }
    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = ConsumoColors.Elevated,
            title = { Text(s("import_title"), color = ConsumoColors.TextPrimary) },
            text = { Text(s("import_text"), color = ConsumoColors.TextSecondary) },
            confirmButton = {
                OutlineButton(s("replace"), borderColor = ConsumoColors.Signal, contentColor = ConsumoColors.Signal) {
                    pendingImport = null
                    vm.importBackup(uri) {}
                    onDismiss()
                }
            },
            dismissButton = {
                OutlineButton(s("cancel")) { pendingImport = null }
            }
        )
    }
}


@Composable
private fun UpdateModal(vm: AppViewModel, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var state by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Checking) }
    LaunchedEffect(Unit) {
        val installed = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        }.getOrDefault("")
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ru.consumo.app.updater.UpdateChecker.fetchLatest()
        }
        state = result.fold(
            onSuccess = { info ->
                if (ru.consumo.app.updater.UpdateChecker.isNewer(info.version, installed)) UpdateUiState.Available(info)
                else UpdateUiState.UpToDate(info.tag)
            },
            onFailure = { UpdateUiState.Error(it.message ?: "") }
        )
    }
    SheetDialog(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetHeader(s("check_updates"), onDismiss)
            when (val st = state) {
                is UpdateUiState.Checking -> Text(s("checking_updates"), color = ConsumoColors.TextSecondary, fontSize = 13.sp)
                is UpdateUiState.UpToDate -> {
                    Text(s("up_to_date"), color = ConsumoColors.Income, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("v" + st.tag.removePrefix("v"), color = ConsumoColors.TextSecondary, fontSize = 12.sp)
                }
                is UpdateUiState.Available -> {
                    Text(s("update_available") + st.info.tag, color = ConsumoColors.Nixie, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    st.info.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                        Text(notes.take(400), color = ConsumoColors.TextSecondary, fontSize = 12.sp)
                    }
                    if (st.info.apkUrl != null) {
                        val scope = rememberCoroutineScope()
                        var downloading by remember(st.info.tag) { mutableStateOf(false) }
                        var failure by remember(st.info.tag) { mutableStateOf<String?>(null) }
                        SignalButton(
                            if (downloading) s("downloading") else s("download_install"),
                            Modifier.fillMaxWidth()
                        ) {
                            if (downloading) return@SignalButton
                            downloading = true
                            failure = null
                            scope.launch {
                                val fileResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    UpdateInstaller.download(ctx, st.info.apkUrl)
                                }
                                fileResult
                                    .onSuccess { file ->
                                        val install = UpdateInstaller.install(ctx, file)
                                        install.exceptionOrNull()?.let { failure = it.message }
                                    }
                                    .onFailure { failure = it.message }
                                downloading = false
                            }
                        }
                        failure?.let { message ->
                            val text = if (message == "install_permission") s("install_permission") else s("install_failed") + ": " + message
                            Text(text, color = ConsumoColors.Expense, fontSize = 12.sp)
                        }
                    } else {
                        OutlineButton(s("open_release"), Modifier.fillMaxWidth()) {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(st.info.releaseUrl))) }
                        }
                    }
                }
                is UpdateUiState.Error -> {
                    Text(s("download_error"), color = ConsumoColors.Expense, fontSize = 13.sp)
                    Text(st.message.take(200), color = ConsumoColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

private sealed interface UpdateUiState {
    data object Checking : UpdateUiState
    data class UpToDate(val tag: String) : UpdateUiState
    data class Available(val info: ru.consumo.app.updater.ReleaseInfo) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}
