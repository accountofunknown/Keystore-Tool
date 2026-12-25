package com.cardscan.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardSlotConfig
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.ui.theme.CardScanThemeTokens
import com.cardscan.app.ui.theme.MonoLargeStyle
import com.cardscan.app.ui.theme.MonoSmallStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataResultCard(
    template: CardTemplate,
    rowValues: Map<String, String>,
    badgeRightText: String,
    sheetName: String,
    modifier: Modifier = Modifier,
    onCopyCard: (() -> Unit)? = null,
) {
    val semantic = CardScanThemeTokens.semantic
    val scale = template.fontScale.multiplier
    val isCompact = template.density == CardDensity.COMPACT
    val cardPadding = if (isCompact) 12.dp else 16.dp
    val accentColor = Color(template.accentPreset.hex)

    val orderedSlots = template.slots
        .filter { it.visible && it.role != SlotRole.HIDDEN }
        .sortedBy { it.order }

    val bannerSlot = orderedSlots.firstOrNull { it.role == SlotRole.TOP_BANNER }
    val titleSlots = orderedSlots.filter { it.role == SlotRole.CARD_TITLE }
    val subtitleSlots = orderedSlots.filter { it.role == SlotRole.SUBTITLE }
    val pillSlots = orderedSlots.filter { it.role == SlotRole.PILL_TAG }
    val specSlots = orderedSlots.filter { it.role == SlotRole.TWO_COL_SPEC }
    val fullRowSlots = orderedSlots.filter { it.role == SlotRole.FULL_WIDTH }

    val bannerText = bannerSlot?.let { rowValues[it.columnName] }.orEmpty().ifBlank { "MATCHED" }
    val bannerColor = resolveSemanticBannerColor(
        bannerValue = bannerText,
        defaultAccent = accentColor,
        success = semantic.success,
        warning = semantic.warning,
        error = MaterialTheme.colorScheme.error,
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Status Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bannerColor)
                    .padding(horizontal = cardPadding, vertical = if (isCompact) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = bannerText.uppercase(),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = (13f * scale).sp,
                            letterSpacing = 0.4.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = badgeRightText,
                    style = MonoSmallStyle.copy(fontSize = (12f * scale).sp),
                    color = Color.White.copy(alpha = 0.92f),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(cardPadding),
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp),
            ) {
                // Title + Subtitle + Copy button row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        val titleValue = titleSlots.firstOrNull()
                            ?.let { rowValues[it.columnName] }
                            ?.takeIf { it.isNotBlank() }
                            ?: rowValues.values.firstOrNull { it.isNotBlank() }
                            ?: "Unnamed Record"

                        Text(
                            text = titleValue,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = (20f * scale).sp,
                                lineHeight = (26f * scale).sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        if (subtitleSlots.isNotEmpty()) {
                            val subText = subtitleSlots.mapNotNull { slot ->
                                val v = rowValues[slot.columnName]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                if (template.showColumnLabels && subtitleSlots.size == 1) {
                                    "${slot.displayLabel}: $v"
                                } else {
                                    v
                                }
                            }.joinToString("  •  ")

                            if (subText.isNotEmpty()) {
                                Text(
                                    text = subText,
                                    style = MonoSmallStyle.copy(fontSize = (12.5f * scale).sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (onCopyCard != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            IconButton(
                                onClick = onCopyCard,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy card details",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // Pill Tags
                if (pillSlots.isNotEmpty() || (!isCompact && sheetName.isNotBlank())) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        pillSlots.forEach { slot ->
                            val value = rowValues[slot.columnName]?.takeIf { it.isNotBlank() } ?: return@forEach
                            val text = if (template.showColumnLabels) "${slot.displayLabel}: $value" else value
                            val pillBg = if (slot.highlighted) {
                                accentColor.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                            val pillFg = if (slot.highlighted) accentColor else MaterialTheme.colorScheme.onSurface
                            Surface(
                                shape = CircleShape,
                                color = pillBg,
                                contentColor = pillFg,
                            ) {
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = (12f * scale).sp,
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        if (sheetName.isNotBlank() && !isCompact) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ) {
                                Text(
                                    text = "Sheet: $sheetName",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = (11.5f * scale).sp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                // Spec Grid (2-Column) & Full-Width Rows
                if (specSlots.isNotEmpty() || fullRowSlots.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }

                specSlots.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { slot ->
                            SpecCellBox(
                                slot = slot,
                                value = rowValues[slot.columnName].orEmpty().ifBlank { "—" },
                                showLabel = template.showColumnLabels,
                                scale = scale,
                                isCompact = isCompact,
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                fullRowSlots.forEach { slot ->
                    SpecCellBox(
                        slot = slot,
                        value = rowValues[slot.columnName].orEmpty().ifBlank { "—" },
                        showLabel = template.showColumnLabels,
                        scale = scale,
                        isCompact = isCompact,
                        accentColor = accentColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecCellBox(
    slot: CardSlotConfig,
    value: String,
    showLabel: Boolean,
    scale: Float,
    isCompact: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (slot.highlighted) {
        accentColor.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val border = if (slot.highlighted) {
        BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    } else {
        null
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = border,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (isCompact) 10.dp else 12.dp,
                vertical = if (isCompact) 8.dp else 10.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (showLabel) {
                Text(
                    text = slot.displayLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = (11.5f * scale).sp),
                    color = if (slot.highlighted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = MonoLargeStyle.copy(
                    fontSize = (14.5f * scale).sp,
                    fontWeight = if (slot.highlighted) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = if (slot.highlighted) accentColor else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun NotFoundResultCard(
    scannedCode: String,
    searchedSheets: List<String>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "NOT IN SHEET",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onError,
                )
            }
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = scannedCode,
                    style = MonoLargeStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val detail = if (searchedSheets.isEmpty()) {
                    "No active spreadsheet loaded. Import an Excel or CSV file in the Sheets tab."
                } else {
                    "No matching key found in ${searchedSheets.joinToString(", ")}. Check your Barcode & QR Key Columns in Sheets."
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun resolveSemanticBannerColor(
    bannerValue: String,
    defaultAccent: Color,
    success: Color,
    warning: Color,
    error: Color,
): Color {
    val lower = bannerValue.lowercase()
    return when {
        listOf("ready", "dispatch", "ok", "matched", "in stock", "active", "approved", "verified")
            .any { lower.contains(it) } -> success
        listOf("hold", "pending", "low", "review", "wait", "backorder", "quarantine")
            .any { lower.contains(it) } -> warning
        listOf("error", "missing", "rtv", "damage", "reject", "expired", "out of stock", "blocked")
            .any { lower.contains(it) } -> error
        else -> defaultAccent
    }
}
