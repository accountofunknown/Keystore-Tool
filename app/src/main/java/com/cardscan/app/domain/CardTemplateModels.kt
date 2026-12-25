package com.cardscan.app.domain

import kotlinx.serialization.Serializable

@Serializable
enum class SlotRole(val label: String) {
    TOP_BANNER("Top Banner"),
    CARD_TITLE("Card Title"),
    SUBTITLE("Subtitle"),
    PILL_TAG("Pill Tag"),
    TWO_COL_SPEC("2-Col Spec"),
    FULL_WIDTH("Full-Width Row"),
    HIDDEN("Hidden"),
}

@Serializable
enum class CardDensity(val label: String) {
    STANDARD("Standard"),
    COMPACT("Compact"),
}

@Serializable
enum class CardFontScale(val label: String, val multiplier: Float) {
    SMALL("Small", 0.90f),
    MEDIUM("Medium", 1.0f),
    LARGE("Large", 1.15f),
}

@Serializable
enum class AccentPreset(val label: String, val hex: Long) {
    TERRACOTTA("Terracotta", 0xFF972B19),
    COBALT("Cobalt", 0xFF1960A3),
    FOREST("Forest", 0xFF166534),
    TEAL("Teal", 0xFF005B6B),
    AMBER("Amber", 0xFFB45309),
    SLATE("Slate", 0xFF334155),
}

@Serializable
data class CardSlotConfig(
    val columnName: String,
    val displayLabel: String = columnName,
    val role: SlotRole = SlotRole.TWO_COL_SPEC,
    val visible: Boolean = true,
    val highlighted: Boolean = false,
    val order: Int = 0,
)

@Serializable
data class CardTemplate(
    val id: String,
    val workbookId: Long,
    val sheetName: String,
    val name: String,
    val density: CardDensity = CardDensity.STANDARD,
    val showColumnLabels: Boolean = true,
    val fontScale: CardFontScale = CardFontScale.MEDIUM,
    val accentPreset: AccentPreset = AccentPreset.TERRACOTTA,
    val slots: List<CardSlotConfig> = emptyList(),
)

/**
 * Generates an intelligent default card template from a worksheet's column headers.
 */
object DefaultTemplateBuilder {

    private val statusHints = listOf("status", "state", "dispatch", "action", "rtv", "offer", "flag", "priority")
    private val titleHints = listOf("name", "title", "item", "product", "description", "desc", "article")
    private val subtitleHints = listOf("sku", "code", "barcode", "ean", "upc", "qr", "id", "part")
    private val pillHints = listOf("zone", "category", "cat", "dept", "department", "type", "brand", "tag", "group")

    fun buildDefault(
        id: String,
        workbookId: Long,
        sheetName: String,
        templateName: String,
        columns: List<String>,
        keyColumns: Set<String>,
    ): CardTemplate {
        var hasBanner = false
        var hasTitle = false
        var hasSubtitle = false

        val slots = columns.mapIndexed { index, col ->
            val lower = col.lowercase()
            val role = when {
                !hasBanner && statusHints.any { lower.contains(it) } -> {
                    hasBanner = true
                    SlotRole.TOP_BANNER
                }
                !hasTitle && titleHints.any { lower.contains(it) } -> {
                    hasTitle = true
                    SlotRole.CARD_TITLE
                }
                !hasSubtitle && (keyColumns.contains(col) || subtitleHints.any { lower.contains(it) }) -> {
                    hasSubtitle = true
                    SlotRole.SUBTITLE
                }
                pillHints.any { lower.contains(it) } -> SlotRole.PILL_TAG
                else -> SlotRole.TWO_COL_SPEC
            }
            CardSlotConfig(
                columnName = col,
                displayLabel = col,
                role = role,
                visible = true,
                highlighted = role == SlotRole.TOP_BANNER,
                order = index,
            )
        }.toMutableList()

        // Ensure at least one Card Title exists if none matched heuristics
        if (!hasTitle && slots.isNotEmpty()) {
            val candidateIndex = slots.indexOfFirst { it.role == SlotRole.TWO_COL_SPEC }
                .takeIf { it >= 0 } ?: 0
            slots[candidateIndex] = slots[candidateIndex].copy(role = SlotRole.CARD_TITLE)
        }

        return CardTemplate(
            id = id,
            workbookId = workbookId,
            sheetName = sheetName,
            name = templateName,
            slots = slots,
        )
    }
}
