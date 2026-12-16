package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.logging.AppLogger
import com.example.logging.CrashReport
import com.example.logging.LogLevel
import com.example.ui.components.WrapRow
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.glass.LiquidGlassTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Built-in Developer Logs & Crash Reporting screen accessible exclusively from Settings.
 * Matches ImageConv's Liquid Glass Settings aesthetic while providing live log streaming,
 * level filtering, search, per-entry and bulk copy, .txt SAF export, local crash recovery,
 * and configurable rotating storage limits.
 */
@Composable
fun DeveloperLogsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val allLogs by AppLogger.logs.collectAsStateWithLifecycle()
    val crashReports by AppLogger.crashReports.collectAsStateWithLifecycle()
    val storageLimit by AppLogger.storageLimit.collectAsStateWithLifecycle()
    val storageUsageBytes by AppLogger.storageUsageBytes.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            AppLogger.refreshFromDisk()
        }
    }

    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Live Logs, 1 = Crash Reports
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedLevels by remember { mutableStateOf(LogLevel.entries.toSet()) }
    var showClearLogsDialog by remember { mutableStateOf(false) }
    var showClearCrashesDialog by remember { mutableStateOf(false) }
    var pendingSingleCrashExport by remember { mutableStateOf<CrashReport?>(null) }

    val filteredLogs by remember(allLogs, selectedLevels, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim()
            allLogs
                .asReversed() // newest first for immediate live visibility
                .filter { entry ->
                    entry.level in selectedLevels && (
                        q.isEmpty() ||
                            entry.message.contains(q, ignoreCase = true) ||
                            entry.tag.contains(q, ignoreCase = true) ||
                            entry.level.label.contains(q, ignoreCase = true) ||
                            entry.throwableSummary?.contains(q, ignoreCase = true) == true ||
                            entry.stackTrace?.contains(q, ignoreCase = true) == true
                        )
                }
        }
    }

    val copiedEntryText = stringResource(R.string.developer_logs_copied_entry)
    val copiedAllText = pluralStringResource(
        R.plurals.developer_logs_copied_all,
        filteredLogs.size,
        filteredLogs.size
    )
    val copiedCrashText = stringResource(R.string.developer_logs_copied_crash)
    val exportedOkText = stringResource(R.string.developer_logs_exported_ok)
    val exportedFailText = stringResource(R.string.developer_logs_exported_failed)
    val clearedText = stringResource(R.string.developer_logs_cleared)
    val crashesClearedText = stringResource(R.string.developer_logs_crashes_cleared)

    val exportAllLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { destUri ->
        if (destUri != null) {
            val entriesToExport = filteredLogs.asReversed() // chronological order in exported .txt
            val filterDesc = buildString {
                val levelsText = if (selectedLevels.size == LogLevel.entries.size) {
                    "All levels"
                } else {
                    selectedLevels.sortedBy { it.priority }.joinToString(", ") { it.label }
                }
                append(levelsText)
                if (searchQuery.isNotBlank()) append(" | query=\"${searchQuery.trim()}\"")
            }
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            AppLogger.exportLogsToStream(
                                outputStream = out,
                                entries = entriesToExport,
                                includeCrashReports = true,
                                filterSummary = filterDesc
                            )
                        } ?: false
                    }.getOrDefault(false)
                }
                snackbarHostState.showSnackbar(if (ok) exportedOkText else exportedFailText)
            }
        }
    }

    val exportCrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { destUri ->
        val targetReport = pendingSingleCrashExport
        pendingSingleCrashExport = null
        if (destUri != null && targetReport != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            out.write(targetReport.toPlainTextReport().toByteArray(Charsets.UTF_8))
                            out.flush()
                            true
                        } ?: false
                    }.getOrDefault(false)
                }
                snackbarHostState.showSnackbar(if (ok) exportedOkText else exportedFailText)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 84.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Segmented tab selector: Live Logs | Crash Reports
                item(key = "tab_switcher") {
                    DevLogsSegmentedTabs(
                        activeTab = activeTab,
                        logCount = allLogs.size,
                        crashCount = crashReports.size,
                        onSelectTab = { activeTab = it }
                    )
                }

                // Storage & Rotation control card
                item(key = "storage_card") {
                    StorageLimitSettingsCard(
                        storageUsageBytes = storageUsageBytes,
                        currentLimit = storageLimit,
                        onSelectLimit = { limit ->
                            scope.launch(Dispatchers.IO) {
                                AppLogger.setStorageLimit(limit)
                            }
                        }
                    )
                }

                if (activeTab == 0) {
                    // Search + Level Filters + Bulk Actions
                    item(key = "controls_card") {
                        LiveLogsControlPanel(
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            selectedLevels = selectedLevels,
                            allLogs = allLogs,
                            filteredCount = filteredLogs.size,
                            onToggleLevel = { level ->
                                selectedLevels = if (level in selectedLevels) {
                                    val next = selectedLevels - level
                                    next.ifEmpty { LogLevel.entries.toSet() }
                                } else {
                                    selectedLevels + level
                                }
                            },
                            onSelectAllLevels = { selectedLevels = LogLevel.entries.toSet() },
                            onCopyAll = {
                                val chronological = filteredLogs.asReversed()
                                val text = AppLogger.buildExportText(
                                    entries = chronological,
                                    includeCrashReports = false,
                                    filterSummary = if (selectedLevels.size == LogLevel.entries.size) {
                                        "All levels"
                                    } else {
                                        selectedLevels.sortedBy { it.priority }.joinToString(", ") { it.label }
                                    }
                                )
                                if (copyTextToClipboard(context, "ImageConv Logs", text)) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(copiedAllText)
                                    }
                                }
                            },
                            onExportTxt = {
                                exportAllLauncher.launch(AppLogger.suggestedExportFileName())
                            },
                            onClearLogs = { showClearLogsDialog = true }
                        )
                    }

                    if (filteredLogs.isEmpty()) {
                        item(key = "empty_logs") {
                            EmptyLogsStateCard(
                                icon = Icons.Outlined.Terminal,
                                title = stringResource(R.string.developer_logs_empty_title),
                                body = stringResource(R.string.developer_logs_empty_body)
                            )
                        }
                    } else {
                        items(
                            items = filteredLogs,
                            key = { "log_${it.id}" }
                        ) { entry ->
                            LogEntryCard(
                                entry = entry,
                                onCopy = {
                                    if (copyTextToClipboard(context, "ImageConv Log", entry.toDetailedText())) {
                                        scope.launch { snackbarHostState.showSnackbar(copiedEntryText) }
                                    }
                                }
                            )
                        }
                    }
                } else {
                    // Crash Reports Tab
                    if (crashReports.isNotEmpty()) {
                        item(key = "crashes_actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidGlassButton(
                                    onClick = { exportAllLauncher.launch(AppLogger.suggestedExportFileName()) },
                                    tone = GlassTone.Cobalt,
                                    cornerRadius = 16.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("crashes_export_bundle_button")
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.developer_logs_export_txt), maxLines = 1)
                                }

                                LiquidGlassButton(
                                    onClick = { showClearCrashesDialog = true },
                                    tone = GlassTone.Error,
                                    cornerRadius = 16.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("crashes_clear_all_button")
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.developer_logs_clear), maxLines = 1)
                                }
                            }
                        }

                        items(
                            items = crashReports,
                            key = { "crash_${it.id}" }
                        ) { report ->
                            CrashReportCard(
                                report = report,
                                onCopy = {
                                    if (copyTextToClipboard(context, "ImageConv Crash Report", report.toPlainTextReport())) {
                                        scope.launch { snackbarHostState.showSnackbar(copiedCrashText) }
                                    }
                                },
                                onExport = {
                                    pendingSingleCrashExport = report
                                    exportCrashLauncher.launch(AppLogger.suggestedCrashExportFileName(report))
                                },
                                onDelete = {
                                    scope.launch(Dispatchers.IO) {
                                        AppLogger.deleteCrashReport(report.id)
                                    }
                                }
                            )
                        }
                    } else {
                        item(key = "empty_crashes") {
                            EmptyLogsStateCard(
                                icon = Icons.Outlined.BugReport,
                                title = stringResource(R.string.developer_logs_no_crashes_title),
                                body = stringResource(R.string.developer_logs_no_crashes_body)
                            )
                        }
                    }
                }
            }
        }

        LiquidGlassTopBar(
            title = stringResource(R.string.developer_logs_title),
            subtitle = stringResource(R.string.developer_logs_subtitle),
            backdrop = null,
            navigationIcon = {
                LiquidGlassIconButton(
                    onClick = onNavigateBack,
                    backdrop = null,
                    modifier = Modifier.testTag("developer_logs_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.navigate_back_cd)
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        )
    }

    if (showClearLogsDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsDialog = false },
            title = { Text(stringResource(R.string.developer_logs_clear_confirm_title)) },
            text = { Text(stringResource(R.string.developer_logs_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearLogsDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) { AppLogger.clearLogs() }
                            snackbarHostState.showSnackbar(clearedText)
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_logs_button")
                ) {
                    Text(stringResource(R.string.developer_logs_action_confirm_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogsDialog = false }) {
                    Text(stringResource(R.string.developer_logs_action_cancel))
                }
            }
        )
    }

    if (showClearCrashesDialog) {
        AlertDialog(
            onDismissRequest = { showClearCrashesDialog = false },
            title = { Text(stringResource(R.string.developer_logs_clear_crashes_title)) },
            text = { Text(stringResource(R.string.developer_logs_clear_crashes_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCrashesDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) { AppLogger.clearCrashReports() }
                            snackbarHostState.showSnackbar(crashesClearedText)
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_crashes_button")
                ) {
                    Text(stringResource(R.string.developer_logs_action_confirm_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCrashesDialog = false }) {
                    Text(stringResource(R.string.developer_logs_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DevLogsSegmentedTabs(
    activeTab: Int,
    logCount: Int,
    crashCount: Int,
    onSelectTab: (Int) -> Unit
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        tone = GlassTone.Neutral,
        contentPadding = PaddingValues(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SegmentedTabPill(
                label = "${stringResource(R.string.developer_logs_tab_live)} ($logCount)",
                icon = Icons.Outlined.Terminal,
                selected = activeTab == 0,
                tone = GlassTone.Cobalt,
                onClick = { onSelectTab(0) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("dev_logs_tab_live")
            )
            SegmentedTabPill(
                label = "${stringResource(R.string.developer_logs_tab_crashes)} ($crashCount)",
                icon = Icons.Outlined.BugReport,
                selected = activeTab == 1,
                tone = if (crashCount > 0) GlassTone.Error else GlassTone.Cobalt,
                onClick = { onSelectTab(1) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("dev_logs_tab_crashes")
            )
        }
    }
}

@Composable
private fun SegmentedTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    tone: GlassTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        modifier = modifier.heightIn(min = 50.dp),
        cornerRadius = 16.dp,
        tone = if (selected) tone else GlassTone.Neutral,
        blurRadius = 12.dp,
        enableLens = selected,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        onClick = onClick,
        role = Role.Tab
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LiveLogsControlPanel(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedLevels: Set<LogLevel>,
    allLogs: List<com.example.logging.LogEntry>,
    filteredCount: Int,
    onToggleLevel: (LogLevel) -> Unit,
    onSelectAllLevels: () -> Unit,
    onCopyAll: () -> Unit,
    onExportTxt: () -> Unit,
    onClearLogs: () -> Unit
) {
    val counts = remember(allLogs) {
        LogLevel.entries.associateWith { lvl -> allLogs.count { it.level == lvl } }
    }
    val allSelected = selectedLevels.size == LogLevel.entries.size

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        tone = GlassTone.Neutral,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.developer_logs_search_hint),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("dev_logs_clear_search")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = stringResource(R.string.developer_logs_search_clear_cd)
                            )
                        }
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dev_logs_search_input")
            )

            // Level filter chips (binary-stable WrapRow)
            WrapRow(horizontalSpacing = 8.dp, verticalSpacing = 8.dp) {
                FilterChipPill(
                    label = "${stringResource(R.string.developer_logs_filter_all)} (${allLogs.size})",
                    selected = allSelected,
                    tone = GlassTone.Cobalt,
                    onClick = onSelectAllLevels,
                    modifier = Modifier.testTag("dev_logs_filter_all")
                )

                listOf(LogLevel.INFO, LogLevel.DEBUG, LogLevel.WARNING, LogLevel.ERROR).forEach { level ->
                    val selected = level in selectedLevels
                    val tone = when (level) {
                        LogLevel.ERROR -> GlassTone.Error
                        LogLevel.WARNING -> GlassTone.Amber
                        LogLevel.INFO -> GlassTone.Cobalt
                        LogLevel.DEBUG -> GlassTone.Emerald
                    }
                    FilterChipPill(
                        label = "${level.label} (${counts[level] ?: 0})",
                        selected = selected,
                        tone = tone,
                        onClick = { onToggleLevel(level) },
                        modifier = Modifier.testTag("dev_logs_filter_${level.name.lowercase()}")
                    )
                }
            }

            // Action row: Copy All • Export .txt • Clear
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassButton(
                    onClick = onCopyAll,
                    enabled = filteredCount > 0,
                    tone = GlassTone.Neutral,
                    cornerRadius = 15.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dev_logs_copy_all_button")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.developer_logs_copy_all),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                LiquidGlassButton(
                    onClick = onExportTxt,
                    tone = GlassTone.Cobalt,
                    cornerRadius = 15.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dev_logs_export_button")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.developer_logs_export_txt),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }

                LiquidGlassButton(
                    onClick = onClearLogs,
                    enabled = allLogs.isNotEmpty(),
                    tone = GlassTone.Error,
                    cornerRadius = 15.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("dev_logs_clear_button")
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.developer_logs_clear),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    tone: GlassTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassCard(
        modifier = modifier.heightIn(min = 48.dp),
        cornerRadius = 14.dp,
        tone = if (selected) tone else GlassTone.Neutral,
        blurRadius = 12.dp,
        enableLens = selected,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        onClick = onClick
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun EmptyLogsStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        tone = GlassTone.Neutral,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(14.dp)
                        .size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
