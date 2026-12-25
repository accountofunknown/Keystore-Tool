package com.cardscan.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.cardscan.app.data.export.ExportColumn
import com.cardscan.app.data.export.ExportFormat
import com.cardscan.app.data.export.ScanLogExporter
import com.cardscan.app.domain.ScanLogRecord
import com.cardscan.app.domain.ScanTallyItem
import com.cardscan.app.ui.components.CardScanFilterChip
import com.cardscan.app.ui.components.StatusBadge
import com.cardscan.app.ui.theme.CardScanThemeTokens
import com.cardscan.app.ui.theme.MonoLargeStyle
import com.cardscan.app.ui.theme.MonoSmallStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    MATCHED("Matched"),
    MISSING("Missing"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    scanLogs: List<ScanLogRecord>,
    scanTally: List<ScanTallyItem>,
    onSelectCode: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantic = CardScanThemeTokens.semantic
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    var showTallyMode by remember { mutableStateOf(true) }
    var activeFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showExportPanel by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    var exportFormat by remember { mutableStateOf(ExportFormat.CSV) }
    var exportFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var selectedExportCols by remember {
        mutableStateOf(
            setOf(
                ExportColumn.BARCODE_ID,
                ExportColumn.ITEM_NAME,
                ExportColumn.STATUS,
                ExportColumn.SCAN_COUNT,
                ExportColumn.DETAIL,
            )
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear Scan History?") },
            text = { Text("This will remove all ${scanLogs.size} recorded scans and reset count tallies.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearHistory()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) { Text("Cancel") }
            },
        )
    }

    val filteredTally = remember(scanTally, activeFilter) {
        when (activeFilter) {
            HistoryFilter.ALL -> scanTally
            HistoryFilter.MATCHED -> scanTally.filter { it.matched }
            HistoryFilter.MISSING -> scanTally.filter { !it.matched }
        }
    }

    val filteredLogs = remember(scanLogs, activeFilter) {
        when (activeFilter) {
            HistoryFilter.ALL -> scanLogs
            HistoryFilter.MATCHED -> scanLogs.filter { it.matched }
            HistoryFilter.MISSING -> scanLogs.filter { !it.matched }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Scan Log & Tally",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${scanLogs.size} scans recorded",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (scanLogs.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                IconButton(
                                    onClick = { showClearConfirmDialog = true },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = "Clear history",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = { showExportPanel = !showExportPanel },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text("Export", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(modifier = Modifier.padding(3.dp)) {
                            listOf(true to "Count Tally", false to "Log").forEach { (isTally, title) ->
                                val selected = showTallyMode == isTally
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.clickable { showTallyMode = isTally },
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HistoryFilter.entries.forEach { filter ->
                            CardScanFilterChip(
                                label = filter.label,
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                showCheckWhenSelected = false,
                            )
                        }
                    }
                }
            }
        }

        if (showExportPanel) {
            val exportItems = when (exportFilter) {
                HistoryFilter.ALL -> scanTally
                HistoryFilter.MATCHED -> scanTally.filter { it.matched }
                HistoryFilter.MISSING -> scanTally.filter { !it.matched }
            }
            val orderedCols = ExportColumn.entries.filter { selectedExportCols.contains(it) }
            val exportedText = remember(exportItems, exportFormat, orderedCols) {
                ScanLogExporter.export(exportItems, exportFormat, orderedCols)
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Export Data", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "CardScan_Log.${exportFormat.extension}",
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { showExportPanel = false }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close export")
                        }
                    }

                    Text("OUTPUT FORMAT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExportFormat.entries.forEach { fmt ->
                            CardScanFilterChip(
                                label = fmt.label,
                                selected = exportFormat == fmt,
                                onClick = { exportFormat = fmt },
                                showCheckWhenSelected = false,
                            )
                        }
                    }

                    Text("ROWS TO INCLUDE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val matchedCount = scanTally.count { it.matched }
                        val missingCount = scanTally.size - matchedCount
                        CardScanFilterChip(
                            label = "All (${scanTally.size})",
                            selected = exportFilter == HistoryFilter.ALL,
                            onClick = { exportFilter = HistoryFilter.ALL },
                            showCheckWhenSelected = false,
                        )
                        CardScanFilterChip(
                            label = "Matched ($matchedCount)",
                            selected = exportFilter == HistoryFilter.MATCHED,
                            onClick = { exportFilter = HistoryFilter.MATCHED },
                            showCheckWhenSelected = false,
                        )
                        CardScanFilterChip(
                            label = "Missing ($missingCount)",
                            selected = exportFilter == HistoryFilter.MISSING,
                            onClick = { exportFilter = HistoryFilter.MISSING },
                            showCheckWhenSelected = false,
                        )
                    }

                    Text("COLUMNS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExportColumn.entries.forEach { col ->
                            val selected = selectedExportCols.contains(col)
                            CardScanFilterChip(
                                label = col.label,
                                selected = selected,
                                onClick = {
                                    val next = selectedExportCols.toMutableSet()
                                    if (selected && next.size > 1) next.remove(col) else next.add(col)
                                    selectedExportCols = next
                                },
                                selectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                selectedContentColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = exportedText.lines().take(6).joinToString("\n"),
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("CardScan Export", exportedText))
                                Toast.makeText(context, "Copied ${exportFormat.label} to clipboard.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  Copy ${exportFormat.label}", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                shareExportFile(context, exportedText, exportFormat)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(vertical = 10.dp),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  Share File", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        if ((showTallyMode && filteredTally.isEmpty()) || (!showTallyMode && filteredLogs.isEmpty())) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No scans recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (showTallyMode) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredTally.forEach { item ->
                    Surface(
                        onClick = { onSelectCode(item.scannedCode) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = item.scannedCode,
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    StatusBadge(
                                        text = if (item.matched) "Matched" else "Not in Sheet",
                                        containerColor = if (item.matched) semantic.successContainer else MaterialTheme.colorScheme.errorContainer,
                                        contentColor = if (item.matched) semantic.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                                Text(
                                    text = item.itemTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val subtitle = buildString {
                                    if (item.primaryDetail.isNotBlank()) {
                                        append(item.primaryDetail)
                                        append(" · ")
                                    }
                                    append("Last scanned ${timeFormatter.format(Date(item.lastScannedAt))}")
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "${item.scanCount}×",
                                        style = MonoLargeStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = if (item.scanCount == 1) "scan" else "scans",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredLogs.forEach { record ->
                    Surface(
                        onClick = { onSelectCode(record.scannedCode) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(record.scannedCode, style = MonoSmallStyle)
                                    StatusBadge(
                                        text = if (record.matched) "Matched" else "Missing",
                                        containerColor = if (record.matched) semantic.successContainer else MaterialTheme.colorScheme.errorContainer,
                                        contentColor = if (record.matched) semantic.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                                Text(
                                    text = record.itemTitle ?: "Unmapped Barcode",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                            Text(
                                text = timeFormatter.format(Date(record.scannedAt)),
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

private fun shareExportFile(context: Context, content: String, format: ExportFormat) {
    runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "CardScan_Log.${format.extension}")
        file.writeText(content)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Scan Log"))
    }.onFailure {
        Toast.makeText(context, "Could not share file: ${it.message}", Toast.LENGTH_SHORT).show()
    }
}
