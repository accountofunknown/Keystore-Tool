// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import spc.keystore.tool.engine.BundleWriter
import spc.keystore.tool.engine.KeystoreInspector

@Composable
internal fun InspectScreen(vm: MainViewModel, showMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var pendingPem by rememberSaveable { mutableStateOf<String?>(null) }

    val inspectPemLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pem-file")) { uri ->
        val pem = pendingPem
        pendingPem = null
        if (uri != null && pem != null) {
            saveToAsync(scope, ctx, uri, showMessage, "Saved upload certificate (.pem)") { out ->
                out.write(pem.toByteArray(StandardCharsets.US_ASCII))
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val (name, bytes) = withContext(Dispatchers.IO) {
                        val b = ctx.contentResolver.openInputStream(uri)?.use { readLimited(it, 2_000_000) }
                            ?: throw IOException("Cannot open the chosen file")
                        queryDisplayNameAndSize(ctx, uri).first to b
                    }
                    vm.loadKeystoreFile(name, bytes)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    vm.inspectError = e.message ?: "Cannot read the file"
                }
            }
        }
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(vm.inspectTab) {
        scrollState.scrollTo(0)
    }

    val onExportPem: (String, String) -> Unit = { suggestedName, pem ->
        pendingPem = pem
        inspectPemLauncher.launch(suggestedName)
    }

    Column(
        modifier = Modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Inspect",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Inspect keystore certificates, APK signing schemes, and installed app signatures. Private keys are never displayed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 3-way Segmented Mode Switcher: Keystore | APK File | Installed App
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InspectTab.entries.forEach { tab ->
                    val active = vm.inspectTab == tab
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) LocalKeystoreToolColors.current.activeSegmentSurface else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .semantics { selected = active }
                            .clickable(role = Role.Tab) { vm.inspectTab = tab },
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        when (vm.inspectTab) {
            InspectTab.KEYSTORE -> {
        // File Picker & Unlock Card
        CardShell {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !vm.inspecting, role = Role.Button) { picker.launch(arrayOf("*/*")) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_doc),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = vm.inspectFileName ?: "Choose .p12 / .pfx file",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = vm.inspectFileSize?.let { "${formatFileSize(it)} · Loaded via SAF" }
                                ?: "Tap to pick via Android file picker",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = if (vm.inspectFileName != null) "Change" else "Browse",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            val isPasswordError = vm.inspectError?.let {
                it.contains("MAC", ignoreCase = true) || it.contains("password", ignoreCase = true)
            } == true

            // Password + Unlock inline row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PasswordInput(
                        value = vm.inspectPassword,
                        onChange = { vm.inspectPassword = it; vm.inspectError = null },
                        placeholder = "Password",
                        error = if (isPasswordError) "" else null,
                        enabled = !vm.inspecting,
                        imeAction = ImeAction.Done,
                        onDone = {
                            focusManager.clearFocus()
                            if (vm.inspectFileName != null && !vm.inspecting) vm.inspect()
                        },
                    )
                }
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        vm.inspect()
                    },
                    enabled = vm.inspectFileName != null && !vm.inspecting,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.height(52.dp),
                ) {
                    if (vm.inspecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text("Unlock", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            vm.inspectError?.let { err ->
                val errorTitle = if (isPasswordError) {
                    "Incorrect keystore password"
                } else {
                    "Unable to inspect keystore"
                }
                ErrorBanner(
                    title = errorTitle,
                    message = err,
                )
            }

            vm.inspectBase64?.let { b64 ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            copyToClipboard(
                                ctx = ctx,
                                label = "Keystore Base64",
                                text = b64,
                                sensitive = true,
                                showMessage = showMessage,
                                alwaysNotifyMessage = "Keystore Base64 copied — contains your encrypted private key; treat as a secret",
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Copy Keystore as Base64 (CI Secret)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Certificate Entry Cards
        vm.inspectEntries.forEach { entry ->
            EntryCard(
                e = entry,
                onExportPem = {
                    val safeAlias = BundleWriter.sanitizeAlias(entry.alias)
                    val fileName = if (safeAlias.isNotEmpty()) "$safeAlias-upload-cert.pem" else "upload_certificate.pem"
                    onExportPem(fileName, entry.certificatePem)
                },
                showMessage = showMessage,
            )
        }

        if (vm.inspectFileName != null) {
            TextButton(
                onClick = {
                    vm.clearInspect()
                    showMessage("Inspected file cleared from memory")
                },
                enabled = !vm.inspecting,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Clear inspected file from memory", style = MaterialTheme.typography.labelLarge)
            }
        }
            }

            InspectTab.APK_FILE -> {
                ApkFileInspectContent(
                    vm = vm,
                    onExportPem = onExportPem,
                    showMessage = showMessage,
                )
            }

            InspectTab.INSTALLED_APP -> {
                InstalledAppInspectContent(
                    vm = vm,
                    onExportPem = onExportPem,
                    showMessage = showMessage,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun EntryCard(
    e: KeystoreInspector.Entry,
    onExportPem: () -> Unit,
    showMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val semantics = LocalKeystoreToolColors.current

    CardShell {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = e.alias,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            CertificateValidityPill(notBefore = e.notBefore, notAfter = e.notAfter)
        }

        // MAC + Key Size Pills
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val macLabel = when {
                e.usesModernMac -> "Hmac${e.macAlgorithm.replace("-", "")} MAC"
                e.macAlgorithm == "SHA-1" -> "Legacy SHA-1 MAC"
                else -> "MAC: ${e.macAlgorithm}"
            }
            StatusPill(
                text = macLabel,
                container = if (e.usesModernMac) semantics.successContainer else MaterialTheme.colorScheme.errorContainer,
                content = if (e.usesModernMac) semantics.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                iconRes = if (e.usesModernMac) R.drawable.ic_shield_check else null,
            )
            StatusPill(
                text = e.keyDescription,
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }

        if (e.isKeyEntry && !e.keyUnlocksWithStorePassword) {
            ErrorBanner(
                title = "Key password differs",
                message = "The private key did not unlock with this password (it may use a separate key password).",
            )
        }

        if (e.isKeyEntry && e.notAfter.time < PLAY_MIN_EXPIRY) {
            ErrorBanner(
                title = "Play Store expiry warning",
                message = "Google Play requires a signing key valid past 22 Oct 2033.",
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        CertificateDetailsSection(
            notBefore = e.notBefore,
            notAfter = e.notAfter,
            subject = e.subject,
            issuer = e.issuer,
        )

        FingerprintWell(
            label = "SHA-256 Fingerprint",
            value = e.sha256,
            onCopy = { copyToClipboard(ctx, "SHA-256", e.sha256, sensitive = false, showMessage = showMessage) },
        )
        FingerprintWell(
            label = "SHA-1 Fingerprint",
            value = e.sha1,
            onCopy = { copyToClipboard(ctx, "SHA-1", e.sha1, sensitive = false, showMessage = showMessage) },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onExportPem,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_save),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Export .pem", style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(
                onClick = {
                    val summary = buildString {
                        appendLine("Alias: ${e.alias}")
                        appendLine("Owner: ${e.subject}")
                        appendLine("Issuer: ${e.issuer}")
                        appendLine("Key: ${e.keyDescription} (${e.sigAlgorithm})")
                        appendLine("Valid from: ${formatDate(e.notBefore)}")
                        appendLine("Valid until: ${formatDate(e.notAfter)}")
                        appendLine("SHA-256: ${e.sha256}")
                        appendLine("SHA-1: ${e.sha1}")
                    }
                    sharePlainText(ctx, summary, "Share certificate info", showMessage)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Share Info", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}


private fun readLimited(input: InputStream, max: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        if (out.size() + n > max) throw IOException("This file is too large to be a keystore")
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
