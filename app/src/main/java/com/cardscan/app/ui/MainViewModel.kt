package com.cardscan.app.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cardscan.app.data.repository.CardScanRepository
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.DefaultTemplateBuilder
import com.cardscan.app.domain.ScanLogRecord
import com.cardscan.app.domain.ScanLookupResult
import com.cardscan.app.domain.ScanTallyItem
import com.cardscan.app.domain.WorkbookSummary
import com.cardscan.app.domain.WorksheetInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class CardScanTab(val label: String) {
    SCAN("Scan"),
    STUDIO("Card Studio"),
    HISTORY("History"),
    SHEETS("Sheets"),
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: CardScanRepository,
) : ViewModel() {

    private val toneGenerator: ToneGenerator? by lazy {
        runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85) }.getOrNull()
    }

    private val _selectedTab = MutableStateFlow(CardScanTab.SCAN)
    val selectedTab: StateFlow<CardScanTab> = _selectedTab.asStateFlow()

    private val _queryInput = MutableStateFlow("")
    val queryInput: StateFlow<String> = _queryInput.asStateFlow()

    private val _soundEnabled = MutableStateFlow(true)
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _continuousMode = MutableStateFlow(true)
    val continuousMode: StateFlow<Boolean> = _continuousMode.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    private val _zoomLevel = MutableStateFlow(1f)
    val zoomLevel: StateFlow<Float> = _zoomLevel.asStateFlow()

    private val _lookupResult = MutableStateFlow<ScanLookupResult>(ScanLookupResult.Idle)
    val lookupResult: StateFlow<ScanLookupResult> = _lookupResult.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _studioSheetName = MutableStateFlow<String?>(null)
    val studioSheetName: StateFlow<String?> = _studioSheetName.asStateFlow()

    val workbooks: StateFlow<List<WorkbookSummary>> = repository.observeWorkbooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedWorkbook: StateFlow<WorkbookSummary?> = workbooks
        .map { list -> list.firstOrNull { it.isSelected } ?: list.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val worksheets: StateFlow<List<WorksheetInfo>> = selectedWorkbook
        .flatMapLatest { wb ->
            if (wb == null) flowOf(emptyList()) else repository.observeWorksheets(wb.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val templates: StateFlow<List<Pair<CardTemplate, Boolean>>> = selectedWorkbook
        .flatMapLatest { wb ->
            if (wb == null) flowOf(emptyList()) else repository.observeTemplates(wb.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scanLogs: StateFlow<List<ScanLogRecord>> = repository.observeScanLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scanTally: StateFlow<List<ScanTallyItem>> = scanLogs
        .map { logs ->
            logs.groupBy { it.scannedCode }
                .values
                .map { group ->
                    val latest = group.maxBy { it.scannedAt }
                    ScanTallyItem(
                        scannedCode = latest.scannedCode,
                        matched = latest.matched,
                        scanCount = group.size,
                        itemTitle = latest.itemTitle ?: if (latest.matched) latest.scannedCode else "Unmapped Barcode",
                        primaryDetail = latest.primaryDetail ?: latest.sheetName.orEmpty(),
                        statusValue = latest.statusValue ?: if (latest.matched) "Matched" else "Not in Sheet",
                        sheetName = latest.sheetName.orEmpty(),
                        lastScannedAt = latest.scannedAt,
                    )
                }
                .sortedByDescending { it.lastScannedAt }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTab(tab: CardScanTab) {
        if (tab != CardScanTab.SCAN) {
            stopScanning()
        }
        _selectedTab.value = tab
    }

    fun openStudioForSheet(sheetName: String) {
        _studioSheetName.value = sheetName
        selectTab(CardScanTab.STUDIO)
    }

    fun setStudioSheet(sheetName: String) {
        _studioSheetName.value = sheetName
    }

    fun updateQueryInput(value: String) {
        _queryInput.value = value
    }

    fun toggleSound() {
        _soundEnabled.value = !_soundEnabled.value
    }

    fun toggleContinuousMode() {
        _continuousMode.value = !_continuousMode.value
    }

    fun toggleScanning() {
        val next = !_isScanning.value
        _isScanning.value = next
        if (!next) _torchEnabled.value = false
    }

    fun stopScanning() {
        _isScanning.value = false
        _torchEnabled.value = false
    }

    fun toggleTorch() {
        _torchEnabled.value = !_torchEnabled.value
    }

    fun cycleZoom() {
        _zoomLevel.value = when (_zoomLevel.value) {
            1f -> 2f
            2f -> 3f
            else -> 1f
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun importFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            runCatching {
                repository.importSpreadsheet(context, uri)
            }.onSuccess {
                _statusBanner.value = "Spreadsheet imported and indexed offline."
            }.onFailure { err ->
                _statusBanner.value = "Import failed: ${err.message ?: "Unsupported file"}"
            }
            _isImporting.value = false
        }
    }

    fun selectWorkbook(workbookId: Long) {
        viewModelScope.launch {
            repository.selectWorkbook(workbookId)
            _lookupResult.value = ScanLookupResult.Idle
        }
    }

    fun deleteWorkbook(workbookId: Long) {
        viewModelScope.launch {
            repository.deleteWorkbook(workbookId)
            _lookupResult.value = ScanLookupResult.Idle
            _statusBanner.value = "Sheet removed from device."
        }
    }

    fun toggleWorksheetActive(workbookId: Long, sheetName: String, active: Boolean) {
        viewModelScope.launch {
            repository.toggleWorksheetActive(workbookId, sheetName, active)
        }
    }

    fun toggleKeyColumn(worksheet: WorksheetInfo, columnName: String) {
        val next = worksheet.keyColumns.toMutableSet()
        if (next.contains(columnName)) {
            if (next.size > 1) next.remove(columnName)
        } else {
            next.add(columnName)
        }
        viewModelScope.launch {
            repository.updateKeyColumns(worksheet.workbookId, worksheet.sheetName, next)
            _statusBanner.value = "Re-indexed ${worksheet.sheetName} keys."
        }
    }

    fun lookupCode(rawCode: String, context: Context? = null, fromCamera: Boolean = false) {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty()) return
        _queryInput.value = trimmed
        viewModelScope.launch {
            val result = repository.lookupBarcode(trimmed)
            _lookupResult.value = result
            if (_selectedTab.value != CardScanTab.SCAN) {
                _selectedTab.value = CardScanTab.SCAN
            }
            if (fromCamera || _soundEnabled.value) {
                playFeedback(context, matched = result is ScanLookupResult.Matched)
            }
        }
    }

    fun selectTemplate(workbookId: Long, sheetName: String, templateId: String) {
        viewModelScope.launch {
            repository.selectTemplate(workbookId, sheetName, templateId)
        }
    }

    fun saveTemplate(template: CardTemplate) {
        viewModelScope.launch {
            repository.saveTemplate(template, select = true)
            _statusBanner.value = "Saved layout \"${template.name}\" for ${template.sheetName}."
        }
    }

    fun createNewTemplate(worksheet: WorksheetInfo, name: String) {
        val trimmed = name.trim().ifBlank { "Custom Card" }
        val template = DefaultTemplateBuilder.buildDefault(
            id = UUID.randomUUID().toString(),
            workbookId = worksheet.workbookId,
            sheetName = worksheet.sheetName,
            templateName = trimmed,
            columns = worksheet.columns,
            keyColumns = worksheet.keyColumns,
        )
        viewModelScope.launch {
            repository.saveTemplate(template, select = true)
            _statusBanner.value = "Created template \"$trimmed\"."
        }
    }

    fun deleteTemplate(templateId: String) {
        viewModelScope.launch {
            repository.deleteTemplate(templateId)
            _statusBanner.value = "Template removed."
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearScanHistory()
            _statusBanner.value = "Scan history cleared."
        }
    }

    private fun playFeedback(context: Context?, matched: Boolean) {
        if (!_soundEnabled.value) return
        runCatching {
            val tone = if (matched) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK
            toneGenerator?.startTone(tone, if (matched) 110 else 200)
        }
        if (context != null) {
            runCatching {
                val duration = if (matched) 45L else 120L
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(
                        VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(
                            VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator?.vibrate(duration)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { toneGenerator?.release() }
    }
}

class MainViewModelFactory(
    private val repository: CardScanRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return MainViewModel(repository) as T
    }
}
