package com.cardscan.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardscan.app.ui.components.CardScanTopBar
import com.cardscan.app.ui.screens.CardStudioScreen
import com.cardscan.app.ui.screens.HistoryScreen
import com.cardscan.app.ui.screens.ScanScreen
import com.cardscan.app.ui.screens.SheetsScreen

@Composable
fun CardScanRoot(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Auto-pause camera and flashlight when app moves to background
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.stopScanning()
    }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val queryInput by viewModel.queryInput.collectAsStateWithLifecycle()
    val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
    val continuousMode by viewModel.continuousMode.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val torchEnabled by viewModel.torchEnabled.collectAsStateWithLifecycle()
    val zoomLevel by viewModel.zoomLevel.collectAsStateWithLifecycle()
    val lookupResult by viewModel.lookupResult.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val studioSheetName by viewModel.studioSheetName.collectAsStateWithLifecycle()

    val workbooks by viewModel.workbooks.collectAsStateWithLifecycle()
    val selectedWorkbook by viewModel.selectedWorkbook.collectAsStateWithLifecycle()
    val worksheets by viewModel.worksheets.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val scanLogs by viewModel.scanLogs.collectAsStateWithLifecycle()
    val scanTally by viewModel.scanTally.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val topSubtitle = selectedWorkbook?.let { wb ->
        "${wb.fileName} · ${wb.totalRows} rows"
    } ?: "No sheet imported"

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CardScanTopBar(
                subtitle = topSubtitle,
                soundEnabled = soundEnabled,
                onToggleSound = viewModel::toggleSound,
                query = queryInput,
                onQueryChange = viewModel::updateQueryInput,
                onSubmitQuery = { viewModel.lookupCode(queryInput, context = context, fromCamera = false) },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                val items = listOf(
                    Triple(CardScanTab.SCAN, Icons.Default.QrCodeScanner, "Scan"),
                    Triple(CardScanTab.STUDIO, Icons.Default.DashboardCustomize, "Card Studio"),
                    Triple(CardScanTab.HISTORY, Icons.Default.History, "History"),
                    Triple(CardScanTab.SHEETS, Icons.Default.TableChart, "Sheets"),
                )
                items.forEach { (tab, icon, label) ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(imageVector = icon, contentDescription = label) },
                        label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (selectedTab) {
            CardScanTab.SCAN -> ScanScreen(
                selectedWorkbook = selectedWorkbook,
                worksheets = worksheets,
                templates = templates,
                lookupResult = lookupResult,
                isScanning = isScanning,
                continuousMode = continuousMode,
                torchEnabled = torchEnabled,
                zoomLevel = zoomLevel,
                onToggleScanning = viewModel::toggleScanning,
                onToggleContinuousMode = viewModel::toggleContinuousMode,
                onToggleTorch = viewModel::toggleTorch,
                onCycleZoom = viewModel::cycleZoom,
                onBarcodeDetected = { code ->
                    viewModel.lookupCode(code, context = context, fromCamera = true)
                },
                onSelectTemplate = viewModel::selectTemplate,
                onCustomizeSlots = viewModel::openStudioForSheet,
                onGoToSheets = { viewModel.selectTab(CardScanTab.SHEETS) },
                modifier = contentModifier,
            )

            CardScanTab.STUDIO -> CardStudioScreen(
                worksheets = worksheets,
                selectedSheetName = studioSheetName,
                templates = templates,
                onSelectSheet = viewModel::setStudioSheet,
                onManageSheets = { viewModel.selectTab(CardScanTab.SHEETS) },
                onSelectTemplate = viewModel::selectTemplate,
                onSaveTemplate = viewModel::saveTemplate,
                onCreateTemplate = viewModel::createNewTemplate,
                onDeleteTemplate = viewModel::deleteTemplate,
                modifier = contentModifier,
            )

            CardScanTab.HISTORY -> HistoryScreen(
                scanLogs = scanLogs,
                scanTally = scanTally,
                onSelectCode = { code -> viewModel.lookupCode(code, context = context, fromCamera = false) },
                onClearHistory = viewModel::clearHistory,
                modifier = contentModifier,
            )

            CardScanTab.SHEETS -> SheetsScreen(
                workbooks = workbooks,
                selectedWorkbook = selectedWorkbook,
                worksheets = worksheets,
                isImporting = isImporting,
                onImportUri = { uri -> viewModel.importFile(context, uri) },
                onSelectWorkbook = viewModel::selectWorkbook,
                onDeleteWorkbook = viewModel::deleteWorkbook,
                onToggleWorksheetActive = viewModel::toggleWorksheetActive,
                onToggleKeyColumn = viewModel::toggleKeyColumn,
                onCustomizeCard = viewModel::openStudioForSheet,
                modifier = contentModifier,
            )
        }
    }
}
