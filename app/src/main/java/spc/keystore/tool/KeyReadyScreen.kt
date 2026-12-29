// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale
import spc.keystore.tool.engine.BundleWriter
import spc.keystore.tool.engine.KeystoreEngine

private enum class ResultSnippetTab(val label: String) {
    BASE64("Base64"),
    GRADLE_CI("Gradle CI"),
    FINGERPRINTS("SHA-256"),
}


@Composable
internal fun KeyReadyScreen(
    vm: MainViewModel,
    r: KeystoreEngine.Result,
    onSaveZip: (String) -> Unit,
    onSaveP12: (String) -> Unit,
    onSavePassword: (String) -> Unit,
    onSavePem: (String) -> Unit,
    showMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val semantics = LocalKeystoreToolColors.current
    var showPassword by remember(r) { mutableStateOf(false) }
    var activeTab by rememberSaveable { mutableStateOf(ResultSnippetTab.BASE64) }

    val safeAlias = BundleWriter.sanitizeAlias(r.alias)
    val zipName = if (safeAlias.isNotEmpty()) "$safeAlias-bundle.zip" else "keystore-bundle.zip"
    val p12Name = if (safeAlias.isNotEmpty()) "$safeAlias.p12" else "release.p12"
    val pemName = if (safeAlias.isNotEmpty()) "$safeAlias-upload-cert.pem" else "upload_certificate.pem"
    val pwName = if (safeAlias.isNotEmpty()) "$safeAlias-password.txt" else "KEYSTORE_PASSWORD.txt"

    val daysFormatted = remember(vm.resultValidityDays) {
        NumberFormat.getIntegerInstance(Locale.US).format(vm.resultValidityDays)
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Memory / Save Status Banner
        val fullyBackedUp = vm.safeToDiscard
        val statusBg = if (fullyBackedUp) semantics.successContainer else semantics.warningContainer
        val statusFg = if (fullyBackedUp) semantics.onSuccessContainer else semantics.onWarningContainer
        val statusTitle = when {
            fullyBackedUp -> when {
                vm.savedP12 && vm.savedZip -> "Saved (.p12 & ZIP)"
                vm.savedP12 -> "Saved .p12 keystore"
                else -> "Saved ZIP bundle"
            }
            vm.hasSavedKeystore -> "Keystore saved · Password not backed up"
            else -> "In memory only · Not yet saved"
        }
        val statusSubtitle = when {
            fullyBackedUp -> "Store the keystore and its password in separate places."
            vm.hasSavedKeystore -> "Save the auto-generated password before wiping."
            else -> "Export your .p12 or ZIP bundle before wiping."
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = statusBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(if (fullyBackedUp) R.drawable.ic_check_circle else R.drawable.ic_memory),
                    contentDescription = null,
                    tint = if (fullyBackedUp) semantics.successAccent else semantics.onWarningContainer,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = statusFg,
                    )
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusFg.copy(alpha = 0.9f),
                    )
                }
            }
        }

        // Card 1: Key Summary + Password Viewer
        CardShell {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Key alias",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = r.alias,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                StatusPill(
                    text = "RSA-${vm.resultKeySize}",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Encryption",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "PBES2 · AES-256",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Validity",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$daysFormatted days",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (vm.resultSubjectDn.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Subject DN",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = vm.resultSubjectDn,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            // Password reveal & copy well
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (r.passwordWasGenerated) "Password (auto-generated)" else "Password",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val passwordDisplay = if (showPassword) {
                            val pw = r.passwordCopy()
                            try {
                                String(pw)
                            } finally {
                                pw.fill('\u0000')
                            }
                        } else {
                            "••••••••••••••••••••••••"
                        }
                        Text(
                            text = passwordDisplay,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            painter = painterResource(
                                if (showPassword) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                            ),
                            contentDescription = if (showPassword) "Hide password" else "Show password",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val pw = r.passwordCopy()
                            try {
                                copyToClipboard(ctx, "Password", String(pw), sensitive = true, showMessage = showMessage)
                            } finally {
                                pw.fill('\u0000')
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = "Copy password",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Card 2: Export Bundle
        CardShell {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Export Bundle",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = zipName,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .toggleable(
                        value = vm.includePasswordInZip,
                        role = Role.Switch,
                        onValueChange = { vm.includePasswordInZip = it },
                    ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Include password in ZIP",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Excluded by default · ZIP still contains your encrypted .p12 private key",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = vm.includePasswordInZip,
                        onCheckedChange = null,
                    )
                }
            }

            Button(
                onClick = { onSaveZip(zipName) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Icon(
                    painter = painterResource(if (vm.savedZip) R.drawable.ic_check else R.drawable.ic_archive),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (vm.savedZip) "Save ZIP Bundle Again" else "Save ZIP Bundle",
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            // 3-tile quick export row: .p12, .pem Cert, Password
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickExportTile(
                    label = ".p12",
                    iconRes = if (vm.savedP12) R.drawable.ic_check else R.drawable.ic_key,
                    highlighted = vm.savedP12,
                    onClick = { onSaveP12(p12Name) },
                    modifier = Modifier.weight(1f),
                )
                QuickExportTile(
                    label = ".pem Cert",
                    iconRes = if (vm.savedPem) R.drawable.ic_check else R.drawable.ic_doc,
                    highlighted = vm.savedPem,
                    onClick = { onSavePem(pemName) },
                    modifier = Modifier.weight(1f),
                )
                QuickExportTile(
                    label = "Password",
                    iconRes = if (vm.savedPassword) R.drawable.ic_check else R.drawable.ic_lock,
                    highlighted = vm.savedPassword,
                    onClick = { onSavePassword(pwName) },
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedButton(
                onClick = {
                    sharePlainText(ctx, r.certificateInfo, "Share certificate info", showMessage)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Share Certificate Info", style = MaterialTheme.typography.labelLarge)
            }
        }

        // Card 3: CI/CD & Fingerprints
        CardShell {
            val snippetPayload = remember(r, activeTab) {
                when (activeTab) {
                    ResultSnippetTab.BASE64 -> r.base64()
                    ResultSnippetTab.GRADLE_CI -> gradleCiSnippet(r.alias)
                    ResultSnippetTab.FINGERPRINTS -> ""
                }
            }
            val snippetPreview = remember(snippetPayload, activeTab) {
                if (activeTab == ResultSnippetTab.BASE64 && snippetPayload.length > 96) {
                    snippetPayload.take(96) + "…"
                } else {
                    snippetPayload
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "CI/CD & Fingerprints",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (activeTab != ResultSnippetTab.FINGERPRINTS) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                val label = if (activeTab == ResultSnippetTab.BASE64) "Keystore Base64" else "Gradle / CI config"
                                copyToClipboard(
                                    ctx = ctx,
                                    label = label,
                                    text = snippetPayload,
                                    sensitive = activeTab == ResultSnippetTab.BASE64,
                                    showMessage = showMessage,
                                    alwaysNotifyMessage = if (activeTab == ResultSnippetTab.BASE64) {
                                        "Keystore Base64 copied — contains your encrypted private key; treat as a secret"
                                    } else {
                                        null
                                    },
                                )
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_copy),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Copy",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ResultSnippetTab.entries.forEach { tab ->
                        val active = activeTab == tab
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) LocalKeystoreToolColors.current.activeSegmentSurface else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .semantics { selected = active }
                                .clickable(role = Role.Tab) { activeTab = tab },
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (activeTab == ResultSnippetTab.FINGERPRINTS) {
                FingerprintWell(
                    label = "SHA-256 Fingerprint",
                    value = r.sha256,
                    onCopy = { copyToClipboard(ctx, "SHA-256", r.sha256, sensitive = false, showMessage = showMessage) },
                )
                FingerprintWell(
                    label = "SHA-1 Fingerprint",
                    value = r.sha1,
                    onCopy = { copyToClipboard(ctx, "SHA-1", r.sha1, sensitive = false, showMessage = showMessage) },
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = snippetPreview,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun QuickExportTile(
    label: String,
    iconRes: Int,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = LocalKeystoreToolColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) semantics.successContainer else MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (highlighted) semantics.successAccent else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) semantics.onSuccessContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ------------------------------------------------------------------------------------------ Screen 3: Inspect


private fun gradleCiSnippet(alias: String): String {
    val safeAlias = alias.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\" + '$')
    return """
    |// app/build.gradle.kts (uses environment variables; never commit passwords)
    |signingConfigs {
    |    create("release") {
    |        val ksPath = System.getenv("KEYSTORE_PATH")
    |        if (!ksPath.isNullOrBlank()) {
    |            storeFile = file(ksPath)
    |            storePassword = System.getenv("KEYSTORE_PASSWORD")
    |            keyAlias = System.getenv("KEY_ALIAS") ?: "$safeAlias"
    |            keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD")
    |        }
    |    }
    |}
    |
    |// GitHub Actions Repository Secrets:
    |//   ANDROID_KEYSTORE_BASE64   = <paste from Copy Base64>
    |//   ANDROID_KEYSTORE_PASSWORD = <your keystore password>
    |//   ANDROID_KEY_ALIAS         = $alias
""".trimMargin()
}
