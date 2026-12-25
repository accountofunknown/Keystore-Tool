package com.cardscan.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardscan.app.domain.AccentPreset
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardFontScale
import com.cardscan.app.domain.CardSlotConfig
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.domain.WorksheetInfo
import com.cardscan.app.ui.components.CardScanFilterChip
import com.cardscan.app.ui.components.DataResultCard
import com.cardscan.app.ui.theme.MonoSmallStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardStudioScreen(
    worksheets: List<WorksheetInfo>,
    selectedSheetName: String?,
    templates: List<Pair<CardTemplate, Boolean>>,
    onSelectSheet: (String) -> Unit,
    onManageSheets: () -> Unit,
    onSelectTemplate: (Long, String, String) -> Unit,
    onSaveTemplate: (CardTemplate) -> Unit,
    onCreateTemplate: (WorksheetInfo, String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (worksheets.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Import a sheet first",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Card Studio lets you design custom card layouts, rename labels, reorder fields, and highlight key columns for each worksheet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onManageSheets,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Go to Sheets")
                }
            }
        }
        return
    }

    val activeSheet = worksheets.firstOrNull { it.sheetName == selectedSheetName } ?: worksheets.first()
    val sheetTemplates = templates.filter { it.first.sheetName == activeSheet.sheetName }
    val persistedTemplate = sheetTemplates.firstOrNull { it.second }?.first
        ?: sheetTemplates.firstOrNull()?.first

    var draft by remember(persistedTemplate?.id, activeSheet.sheetName) {
        mutableStateOf(persistedTemplate)
    }

    LaunchedEffect(persistedTemplate) {
        if (persistedTemplate != null && (draft == null || draft?.id != persistedTemplate.id)) {
            draft = persistedTemplate
        }
    }

    var showNewTemplateDialog by remember { mutableStateOf(false) }
    var newTemplateName by remember { mutableStateOf("") }
    var showRenameTemplateDialog by remember { mutableStateOf(false) }
    var renameTemplateText by remember { mutableStateOf("") }
    var editingLabelSlot by remember { mutableStateOf<CardSlotConfig?>(null) }
    var editingLabelText by remember { mutableStateOf("") }

    if (showNewTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showNewTemplateDialog = false },
            title = { Text("New Card Template") },
            text = {
                OutlinedTextField(
                    value = newTemplateName,
                    onValueChange = { newTemplateName = it },
                    label = { Text("Template name") },
                    placeholder = { Text("e.g. Dispatch Check") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateTemplate(activeSheet, newTemplateName.ifBlank { "Custom Card" })
                        newTemplateName = ""
                        showNewTemplateDialog = false
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewTemplateDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showRenameTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showRenameTemplateDialog = false },
            title = { Text("Rename Template") },
            text = {
                OutlinedTextField(
                    value = renameTemplateText,
                    onValueChange = { renameTemplateText = it },
                    label = { Text("Template name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val current = draft
                        val cleaned = renameTemplateText.trim()
                        if (current != null && cleaned.isNotEmpty()) {
                            draft = current.copy(name = cleaned)
                        }
                        showRenameTemplateDialog = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameTemplateDialog = false }) { Text("Cancel") }
            },
        )
    }

    editingLabelSlot?.let { targetSlot ->
        AlertDialog(
            onDismissRequest = { editingLabelSlot = null },
            title = { Text("Rename Field Label") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Excel column: ${targetSlot.columnName}",
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editingLabelText,
                        onValueChange = { editingLabelText = it },
                        label = { Text("Display label on card") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val current = draft
                        if (current != null) {
                            val updatedSlots = current.slots.map {
                                if (it.columnName == targetSlot.columnName) {
                                    it.copy(displayLabel = editingLabelText.trim().ifBlank { it.columnName })
                                } else {
                                    it
                                }
                            }
                            draft = current.copy(slots = updatedSlots)
                        }
                        editingLabelSlot = null
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingLabelSlot = null }) { Text("Cancel") }
            },
        )
    }

    val currentDraft = draft ?: return

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Worksheet selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "CUSTOMIZE FOR SHEET",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Manage sheets",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.clickable(onClick = onManageSheets),
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                worksheets.forEach { ws ->
                    CardScanFilterChip(
                        label = ws.sheetName,
                        selected = ws.sheetName == activeSheet.sheetName,
                        onClick = { onSelectSheet(ws.sheetName) },
                    )
                }
            }
        }

        // 2. Template preset selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "LAYOUT PRESET",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clickable {
                            renameTemplateText = currentDraft.name
                            showRenameTemplateDialog = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename template",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Rename",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (sheetTemplates.size > 1) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { onDeleteTemplate(currentDraft.id) },
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete template",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Delete",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sheetTemplates.forEach { (tpl, isSelected) ->
                    CardScanFilterChip(
                        label = if (tpl.id == currentDraft.id) currentDraft.name else tpl.name,
                        selected = isSelected,
                        onClick = { onSelectTemplate(tpl.workbookId, tpl.sheetName, tpl.id) },
                    )
                }
                CardScanFilterChip(
                    label = "New",
                    selected = false,
                    onClick = { showNewTemplateDialog = true },
                    leadingIcon = Icons.Default.Add,
                )
            }
        }

        // 3. Live Card Preview
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "LIVE CARD PREVIEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (activeSheet.sampleRow.isNotEmpty()) {
                        "${activeSheet.sheetName} · Sample Row"
                    } else {
                        "${activeSheet.sheetName} · Empty"
                    },
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            DataResultCard(
                template = currentDraft,
                rowValues = activeSheet.sampleRow,
                badgeRightText = "Preview",
                sheetName = activeSheet.sheetName,
            )
        }

        // 4. Density, Labels, Font Size & Accent Color controls
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                            CardDensity.entries.forEach { density ->
                                val active = currentDraft.density == density
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.clickable {
                                        draft = currentDraft.copy(density = density)
                                    },
                                ) {
                                    Text(
                                        text = density.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable {
                            draft = currentDraft.copy(showColumnLabels = !currentDraft.showColumnLabels)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Label,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Labels: ${if (currentDraft.showColumnLabels) "On" else "Off"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Font Size",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardFontScale.entries.forEach { scale ->
                            CardScanFilterChip(
                                label = scale.label,
                                selected = currentDraft.fontScale == scale,
                                onClick = { draft = currentDraft.copy(fontScale = scale) },
                                showCheckWhenSelected = false,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Accent Color",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = currentDraft.accentPreset == preset
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.hex))
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        draft = currentDraft.copy(accentPreset = preset)
                                    },
                            )
                        }
                    }
                }
            }
        }

        // 5. Sheet Column Slots List
        val sortedSlots = currentDraft.slots.sortedBy { it.order }
        val visibleCount = sortedSlots.count { it.visible && it.role != SlotRole.HIDDEN }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sheet Column Slots",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$visibleCount of ${sortedSlots.size} visible",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            sortedSlots.forEachIndexed { index, slot ->
                SlotEditorRow(
                    slot = slot,
                    sampleValue = activeSheet.sampleRow[slot.columnName].orEmpty(),
                    canMoveUp = index > 0,
                    canMoveDown = index < sortedSlots.lastIndex,
                    onMoveUp = {
                        val mutable = sortedSlots.toMutableList()
                        val prev = mutable[index - 1]
                        mutable[index - 1] = slot
                        mutable[index] = prev
                        draft = currentDraft.copy(
                            slots = mutable.mapIndexed { i, item -> item.copy(order = i) }
                        )
                    },
                    onMoveDown = {
                        val mutable = sortedSlots.toMutableList()
                        val next = mutable[index + 1]
                        mutable[index + 1] = slot
                        mutable[index] = next
                        draft = currentDraft.copy(
                            slots = mutable.mapIndexed { i, item -> item.copy(order = i) }
                        )
                    },
                    onRenameLabel = {
                        editingLabelSlot = slot
                        editingLabelText = slot.displayLabel
                    },
                    onToggleHighlight = {
                        draft = currentDraft.copy(
                            slots = currentDraft.slots.map {
                                if (it.columnName == slot.columnName) it.copy(highlighted = !it.highlighted) else it
                            }
                        )
                    },
                    onSelectRole = { newRole ->
                        draft = currentDraft.copy(
                            slots = currentDraft.slots.map {
                                if (it.columnName == slot.columnName) {
                                    it.copy(role = newRole, visible = newRole != SlotRole.HIDDEN)
                                } else {
                                    it
                                }
                            }
                        )
                    },
                )
            }
        }

        Button(
            onClick = { onSaveTemplate(currentDraft) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(
                text = "Save Layout for ${activeSheet.sheetName}",
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SlotEditorRow(
    slot: CardSlotConfig,
    sampleValue: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRenameLabel: () -> Unit,
    onToggleHighlight: () -> Unit,
    onSelectRole: (SlotRole) -> Unit,
) {
    var roleMenuExpanded by remember { mutableStateOf(false) }
    val isHidden = !slot.visible || slot.role == SlotRole.HIDDEN

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isHidden) 0.58f else 1f),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = 1.dp,
            color = if (slot.highlighted && !isHidden) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Move up",
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Move down",
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = slot.displayLabel,
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    IconButton(
                        onClick = onRenameLabel,
                        modifier = Modifier.size(22.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename label",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    IconButton(
                        onClick = onToggleHighlight,
                        modifier = Modifier.size(22.dp),
                    ) {
                        Icon(
                            imageVector = if (slot.highlighted) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Highlight field",
                            tint = if (slot.highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    text = if (sampleValue.isNotBlank()) "e.g. $sampleValue" else "Column: ${slot.columnName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                Surface(
                    onClick = { roleMenuExpanded = true },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (slot.visible) slot.role.label else SlotRole.HIDDEN.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                DropdownMenu(
                    expanded = roleMenuExpanded,
                    onDismissRequest = { roleMenuExpanded = false },
                ) {
                    SlotRole.entries.forEach { role ->
                        DropdownMenuItem(
                            text = { Text(role.label) },
                            onClick = {
                                roleMenuExpanded = false
                                onSelectRole(role)
                            },
                        )
                    }
                }
            }
        }
    }
}
