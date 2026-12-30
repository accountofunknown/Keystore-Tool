// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import spc.keystore.tool.engine.BundleWriter

@Composable
internal fun GenerateScreen(
    vm: MainViewModel,
    onOpenResult: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current
    var showOptionalFields by rememberSaveable { mutableStateOf(false) }
    var confirmReplace by remember { mutableStateOf(false) }
    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("Replace unsaved key?") },
            text = { Text("The key in memory is not fully backed up. Generating a new one destroys it.") },
            confirmButton = {
                TextButton(onClick = { confirmReplace = false; vm.generate() }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Cancel") } },
        )
    }

    val hasOptionalError = OPTIONAL_FORM_FIELDS.any { vm.errors.containsKey(it) }
    val optionalExpanded = showOptionalFields || hasOptionalError
    val chevronRotation by animateFloatAsState(if (optionalExpanded) 180f else 0f, label = "chevron")

    val previewFileName = remember(vm.alias) {
        val sanitized = BundleWriter.sanitizeAlias(vm.alias)
        if (sanitized.isNotEmpty()) "$sanitized.p12" else "release.p12"
    }
    val strength = remember(vm.password) { evaluatePasswordStrength(vm.password) }
    val semantics = LocalKeystoreToolColors.current

    Column(
        modifier = Modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Screen Header
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "New Release Keystore",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Generated on-device with PBES2, AES-256-CBC, and HmacSHA256. Zero network permissions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Active in-memory key quick return banner
        vm.result?.let { active ->
            val fullyBackedUp = vm.safeToDiscard
            val bannerBg = if (fullyBackedUp) semantics.successContainer else semantics.warningContainer
            val bannerFg = if (fullyBackedUp) semantics.onSuccessContainer else semantics.onWarningContainer
            val bannerSub = when {
                fullyBackedUp -> "Saved · Tap to open export options"
                vm.hasSavedKeystore -> "Keystore saved · Tap to save auto-generated password"
                else -> "Not saved yet · Tap to export or wipe"
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = bannerBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenResult),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(if (fullyBackedUp) R.drawable.ic_check_circle else R.drawable.ic_memory),
                        contentDescription = null,
                        tint = if (fullyBackedUp) semantics.successAccent else semantics.onWarningContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Active key in memory: ${active.alias}",
                            style = MaterialTheme.typography.titleSmall,
                            color = bannerFg,
                        )
                        Text(
                            text = bannerSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = bannerFg.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }

        // Quick-Fill Preset Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyPreset.entries.forEach { preset ->
                val selected = vm.selectedPreset == preset
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(CircleShape)
                        .semantics { this.selected = selected }
                        .clickable(enabled = !vm.generating, role = Role.Tab) { vm.applyPreset(preset) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Card 1: Key & Password
        CardShell {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start),
            ) {
                Text(
                    text = "Key & Password",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Text(
                        text = previewFileName,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            LabeledInput(
                label = "Key alias *",
                value = vm.alias,
                onChange = { vm.alias = it; vm.selectedPreset = null; vm.clearFieldError("alias") },
                placeholder = "upload-release",
                error = vm.errors["alias"],
                enabled = !vm.generating,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Password",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (vm.password.isEmpty()) {
                        Text(
                            text = "Auto 128-bit active",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.successAccent,
                        )
                    } else {
                        Text(
                            text = "Reset to auto 128-bit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !vm.generating, role = Role.Button) { vm.password = ""; vm.clearFieldError("password") }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                }
                PasswordInput(
                    value = vm.password,
                    onChange = { vm.password = it; vm.clearFieldError("password") },
                    placeholder = "Leave blank to auto-generate",
                    error = vm.errors["password"],
                    enabled = !vm.generating,
                    imeAction = ImeAction.Next,
                )
                // 3-segment strength bar + label
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.width(108.dp),
                    ) {
                        repeat(3) { index ->
                            val filled = index < strength.segments
                            val barColor = when {
                                !filled -> MaterialTheme.colorScheme.surfaceContainerHighest
                                strength.segments == 1 -> MaterialTheme.colorScheme.error
                                strength.segments == 2 -> semantics.onWarningContainer
                                else -> semantics.successAccent
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(barColor),
                            )
                        }
                    }
                    Text(
                        text = strength.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (strength.segments == 1 && vm.password.isNotEmpty()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Card 2: Certificate Identity
        CardShell {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Certificate Identity",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Embedded in the public X.509 upload certificate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LabeledInput(
                label = "Common name (CN) *",
                value = vm.commonName,
                onChange = { vm.commonName = it; vm.clearFieldError("commonName") },
                placeholder = "Your Name or App",
                error = vm.errors["commonName"],
                enabled = !vm.generating,
                imeAction = ImeAction.Next,
            )
            LabeledInput(
                label = "Organization (O) *",
                value = vm.organization,
                onChange = { vm.organization = it; vm.clearFieldError("organization") },
                placeholder = "Your Studio or Company",
                error = vm.errors["organization"],
                enabled = !vm.generating,
                imeAction = ImeAction.Next,
            )
            LabeledInput(
                label = "Country code (C) *",
                value = vm.country,
                onChange = {
                    vm.country = it.filter { c -> c in 'A'..'Z' || c in 'a'..'z' }.take(2).uppercase(Locale.US)
                    vm.clearFieldError("country")
                },
                placeholder = "IN",
                helper = "2-letter ISO code, e.g. IN or US",
                error = vm.errors["country"],
                enabled = !vm.generating,
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = if (optionalExpanded) ImeAction.Next else ImeAction.Done,
            )

            // Collapsible Optional DN & Validity row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { showOptionalFields = !optionalExpanded }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Optional DN & Validity (OU, City, State, Days)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_down),
                    contentDescription = if (optionalExpanded) "Collapse optional fields" else "Expand optional fields",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation),
                )
            }

            AnimatedVisibility(visible = optionalExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledInput(
                        label = "Organizational unit (OU)",
                        value = vm.orgUnit,
                        onChange = { vm.orgUnit = it; vm.clearFieldError("orgUnit") },
                        placeholder = "Mobile Apps",
                        error = vm.errors["orgUnit"],
                        enabled = !vm.generating,
                        imeAction = ImeAction.Next,
                    )
                    LabeledInput(
                        label = "City / Locality (L)",
                        value = vm.locality,
                        onChange = { vm.locality = it; vm.clearFieldError("locality") },
                        placeholder = "Pune",
                        error = vm.errors["locality"],
                        enabled = !vm.generating,
                        imeAction = ImeAction.Next,
                    )
                    LabeledInput(
                        label = "State / Province (ST)",
                        value = vm.state,
                        onChange = { vm.state = it; vm.clearFieldError("state") },
                        placeholder = "Maharashtra",
                        error = vm.errors["state"],
                        enabled = !vm.generating,
                        imeAction = ImeAction.Next,
                    )
                    LabeledInput(
                        label = "Validity in days",
                        value = vm.validity,
                        onChange = {
                            vm.validity = it.filter { c -> c.isDigit() }.take(5)
                            vm.selectedPreset = null
                            vm.clearFieldError("validityDays")
                        },
                        placeholder = "10000",
                        helper = "Blank = 10,000 days (~27 years)",
                        error = vm.errors["validityDays"],
                        enabled = !vm.generating,
                        keyboard = KeyboardType.Number,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    )
                }
            }
        }

        // Card 3: RSA Key Size
        CardShell {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "RSA Key Size",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "SHA384withRSA",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RSA_KEY_SIZES.forEach { size ->
                        val active = vm.keySize == size
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) LocalKeystoreToolColors.current.activeSegmentSurface else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .semantics { selected = active }
                                .clickable(enabled = !vm.generating, role = Role.Tab) { vm.keySize = size; vm.selectedPreset = null },
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$size",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = when (vm.keySize) {
                    4096 -> "RSA-4096 offers maximum longevity for 27-year Google Play signing keys."
                    3072 -> "RSA-3072 balances high security with faster key generation on mobile CPUs."
                    else -> "RSA-2048 generates quickly and is well suited for internal QA or short-lived keys."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Generate Error Banner
        vm.generateError?.let { err ->
            ErrorBanner(title = "Generation failed", message = err)
        }

        // Primary CTA
        Button(
            onClick = {
                focusManager.clearFocus()
                if (vm.validateForm()) {
                    if (vm.result != null && !vm.safeToDiscard) confirmReplace = true else vm.generate()
                }
            },
            enabled = !vm.generating,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            if (vm.generating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(10.dp))
                Text("Generating RSA-${vm.generatingKeySize}…", style = MaterialTheme.typography.titleSmall)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_key),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Generate Keystore", style = MaterialTheme.typography.titleSmall)
            }
        }

        if (vm.generating) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = if (vm.generatingKeySize == 4096) {
                    "RSA-4096 can take 30 seconds or more on some phones. Keep this screen open."
                } else {
                    "Generating RSA-${vm.generatingKeySize} key pair on-device. Keep this screen open."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}


private data class PasswordStrength(val segments: Int, val label: String)

private fun evaluatePasswordStrength(password: String): PasswordStrength {
    if (password.isEmpty()) return PasswordStrength(3, "Strong · 128-bit auto-generated")
    if (password.any { it.code < 0x20 || it.code > 0x7E }) {
        return PasswordStrength(1, "Use printable ASCII characters only")
    }
    if (password.length < 8) return PasswordStrength(1, "Too short (minimum 8 printable ASCII)")
    var classes = 0
    if (password.any { it.isLowerCase() }) classes++
    if (password.any { it.isUpperCase() }) classes++
    if (password.any { it.isDigit() }) classes++
    if (password.any { !it.isLetterOrDigit() }) classes++
    return when {
        password.length >= 16 && classes >= 3 -> PasswordStrength(3, "Strong password")
        password.length >= 12 && classes >= 2 -> PasswordStrength(2, "Good password")
        else -> PasswordStrength(1, "Fair (12+ chars with mixed types recommended)")
    }
}

internal val PLAY_MIN_EXPIRY: Long = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
    clear()
    set(2033, Calendar.OCTOBER, 22)
}.timeInMillis

private val OPTIONAL_FORM_FIELDS = setOf("orgUnit", "locality", "state", "validityDays")
private val RSA_KEY_SIZES = listOf(2048, 3072, 4096)