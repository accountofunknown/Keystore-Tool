// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import spc.keystore.tool.engine.BundleWriter

@Composable
internal fun ApkFileInspectContent(
    vm: MainViewModel,
    onExportPem: (suggestedName: String, pem: String) -> Unit,
    showMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val semantics = LocalKeystoreToolColors.current

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val (name, size) = queryDisplayNameAndSize(ctx, uri)
            vm.inspectApkFile(ctx, uri, name, size)
        }
    }

    val launchPicker = {
        apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
    }

    val activeResult = vm.apkResult
    val activeError = vm.apkError

    if (vm.apkFileName == null && !vm.inspectingApk) {
        // Empty State
        CardShell {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = launchPicker),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_android),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Choose .apk file",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Tap to pick via Android file picker",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "Browse",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Button(
                onClick = launchPicker,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_folder_open),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Select APK File", style = MaterialTheme.typography.titleSmall)
            }
        }

        // Info card: What gets inspected
        CardShell {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = semantics.successContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            tint = semantics.successAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column {
                    Text(
                        text = "What gets inspected",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "No password or storage permission required",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ApkFeatureBullet("APK Signature Scheme v1 (JAR), v2, v3, and v3.1 detection")
            ApkFeatureBullet("Public X.509 signer certificate, validity dates, and key algorithm")
            ApkFeatureBullet("One-tap SHA-256 and SHA-1 fingerprint copy & .pem export")
        }
        return
    }

    // Selected File Card (Loading, Error, or Loaded)
    CardShell {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !vm.inspectingApk, onClick = launchPicker),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_android),
                    contentDescription = null,
                    tint = if (activeError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vm.apkFileName ?: "selected.apk",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = vm.apkFileSize?.let { "${formatFileSize(it)} · Loaded via SAF" } ?: "Loaded via SAF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Change",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (vm.inspectingApk) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = "Inspecting APK signing blocks and X.509 certificates…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (activeError != null) {
            ErrorBanner(
                title = "Unable to read APK signature",
                message = activeError,
            )
            Button(
                onClick = launchPicker,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_folder_open),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Choose Another APK", style = MaterialTheme.typography.titleSmall)
            }
        }

        if (activeResult != null) {
            ApkMetadataRow(result = activeResult)

            if (activeResult.isUnverifiedFallback) {
                ErrorBanner(
                    title = "Signature not verified",
                    message = "Android PackageManager could not verify this APK's signature. The certificate below was read directly from META-INF without verifying APK integrity — do not trust it for security decisions.",
                )
            }

            if (activeResult.hasKeyRotation) {
                KeyRotationBanner(isV31 = activeResult.schemes.hasV31)
            }
        }
    }

    // Signer Cards
    activeResult?.signers?.forEach { signer ->
        ApkSignerCard(
            title = "Signer #${signer.index} · ${signer.commonName}",
            subtitle = signer.roleSubtitle,
            signer = signer,
            isUnverified = activeResult.isUnverifiedFallback,
            onExportPem = {
                val prefix = BundleWriter.sanitizeAlias(activeResult.packageName ?: signer.commonName)
                    .ifEmpty { "apk-signer" }
                onExportPem("$prefix-signer${signer.index}.pem", signer.certificatePem)
            },
            showMessage = showMessage,
        )
    }

    if (vm.apkFileName != null) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(
                onClick = {
                    vm.clearApkInspect()
                    showMessage("Inspected APK cleared from memory")
                },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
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
}

@Composable
internal fun InstalledAppInspectContent(
    vm: MainViewModel,
    onExportPem: (suggestedName: String, pem: String) -> Unit,
    showMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val focusManager = LocalFocusManager.current
    val semantics = LocalKeystoreToolColors.current
    val iconPx = with(LocalDensity.current) { 36.dp.roundToPx() }

    LaunchedEffect(Unit) {
        vm.ensureInstalledAppsLoaded(ctx)
    }

    val filteredApps = remember(vm.installedApps, vm.appSearchQuery, vm.appFilter) {
        val q = vm.appSearchQuery.trim()
        vm.installedApps.filter { app ->
            val matchesFilter = when (vm.appFilter) {
                AppFilter.USER -> !app.isSystemApp
                AppFilter.SYSTEM -> app.isSystemApp
                AppFilter.ALL -> true
            }
            val matchesQuery = q.isEmpty() ||
                app.appName.contains(q, ignoreCase = true) ||
                app.packageName.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    CardShell {
        // Search Bar
        OutlinedTextField(
            value = vm.appSearchQuery,
            onValueChange = { vm.appSearchQuery = it },
            placeholder = {
                Text(
                    text = "Search app name or package…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = semantics.inputSurface,
                unfocusedContainerColor = semantics.inputSurface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = if (vm.appSearchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { vm.appSearchQuery = "" }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )

        // Filter Chips + App Count
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppFilter.entries.forEach { filter ->
                    val isSelected = vm.appFilter == filter
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(CircleShape)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { vm.appFilter = filter },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            val countSuffix = if (vm.appFilter == AppFilter.SYSTEM) "system" else "apps"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "${filteredApps.size} $countSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Refresh",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (vm.loadingInstalledApps) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !vm.loadingInstalledApps, role = Role.Button) {
                            vm.refreshInstalledApps(ctx)
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }

        if (vm.loadingInstalledApps) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Loading installed apps…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (filteredApps.isEmpty()) {
            Text(
                text = "No installed apps match your filter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = filteredApps, key = { it.packageName }) { app ->
                    val isSelected = vm.selectedPackageName == app.packageName
                    InstalledAppRow(
                        app = app,
                        iconPx = iconPx,
                        isSelected = isSelected,
                        onClick = {
                            focusManager.clearFocus()
                            vm.selectInstalledApp(ctx, app.packageName)
                        },
                    )
                }
            }
        }
    }

    if (vm.inspectingInstalledApp) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    vm.installedAppError?.let { err ->
        ErrorBanner(
            title = "Unable to inspect installed app",
            message = err,
        )
    }

    vm.installedAppResult?.let { res ->
        CardShell {
            ApkMetadataRow(result = res)
            if (res.hasKeyRotation) {
                KeyRotationBanner(isV31 = res.schemes.hasV31)
            }
        }
        res.signers.forEachIndexed { idx, signer ->
            val cardTitle = if (res.signers.size == 1) res.displayTitle else "Signer #${signer.index} · ${signer.commonName}"
            val cardSubtitle = if (res.signers.size == 1) {
                res.packageName ?: signer.roleSubtitle
            } else {
                signer.roleSubtitle
            }
            ApkSignerCard(
                title = cardTitle,
                subtitle = cardSubtitle,
                signer = signer,
                onExportPem = {
                    val prefix = BundleWriter.sanitizeAlias(res.packageName ?: res.displayTitle)
                        .ifEmpty { "app-signer" }
                    val suffix = if (res.signers.size > 1) "-signer${idx + 1}" else ""
                    onExportPem("$prefix$suffix.pem", signer.certificatePem)
                },
                showMessage = showMessage,
            )
        }
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledAppSummary,
    iconPx: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val semantics = LocalKeystoreToolColors.current
    val icon: ImageBitmap? by produceState(
        initialValue = ApkSignatureInspector.getCachedAppIcon(app.packageName),
        key1 = app.packageName,
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                ApkSignatureInspector.loadAppIcon(ctx.applicationContext, app.packageName, iconPx)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) semantics.successContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainer,
        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val loadedIcon = icon
            if (loadedIcon != null) {
                Image(
                    bitmap = loadedIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_android),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    append(app.packageName)
                    if (app.isSystemApp && app.targetSdk > 0) {
                        append(" · API ${app.targetSdk}")
                    } else if (!app.versionName.isNullOrBlank()) {
                        append(" · v${app.versionName}")
                    }
                }
                Text(
                    text = meta,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isSelected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    text = "Inspect",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ApkMetadataRow(result: ApkInspectionResult) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ApkMetaTile(
            label = "Package",
            value = result.packageName ?: "Unknown",
            monospace = true,
            modifier = Modifier.weight(1.45f),
        )
        val verStr = buildString {
            append(result.versionName ?: "—")
            result.versionCode?.let { append(" ($it)") }
        }
        ApkMetaTile(
            label = "Version",
            value = verStr,
            modifier = Modifier.weight(1f),
        )
        if (result.hasKeyRotation) {
            ApkMetaTile(
                label = "Lineage",
                value = "${result.signers.size} Signers",
                modifier = Modifier.weight(0.75f),
            )
        } else {
            ApkMetaTile(
                label = "Target SDK",
                value = result.targetSdk?.let { "API $it" } ?: "—",
                modifier = Modifier.weight(0.75f),
            )
        }
    }
}

@Composable
private fun ApkSignerCard(
    title: String,
    subtitle: String,
    signer: ApkSignerCert,
    isUnverified: Boolean = false,
    onExportPem: () -> Unit,
    showMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val semantics = LocalKeystoreToolColors.current
    val now = remember(signer) { Date() }
    val expired = signer.notAfter.before(now)
    val notYetValid = signer.notBefore.after(now)
    val invalidDate = expired || notYetValid
    val daysLeft = ((signer.notAfter.time - now.time) / 86_400_000L).coerceAtLeast(0L)
    val daysFormatted = remember(daysLeft) { NumberFormat.getIntegerInstance(Locale.US).format(daysLeft) }

    CardShell {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (signer.isRotated) {
                StatusPill(
                    text = "Rotated",
                    container = semantics.warningContainer,
                    content = semantics.onWarningContainer,
                    iconRes = R.drawable.ic_history,
                )
            } else {
                StatusPill(
                    text = when {
                        expired -> "EXPIRED"
                        notYetValid -> "Not yet valid"
                        daysLeft == 0L -> "Valid · <1d"
                        else -> "Valid · ${daysFormatted}d"
                    },
                    container = if (invalidDate) MaterialTheme.colorScheme.errorContainer else semantics.successContainer,
                    content = if (invalidDate) MaterialTheme.colorScheme.onErrorContainer else semantics.onSuccessContainer,
                    iconRes = if (invalidDate) null else R.drawable.ic_check_circle,
                )
            }
        }

        // Scheme, Key Size, and Signature Algorithm Pills
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusPill(
                text = signer.schemeBadge,
                container = when {
                    isUnverified -> MaterialTheme.colorScheme.errorContainer
                    signer.isRotated -> MaterialTheme.colorScheme.surfaceContainer
                    else -> semantics.successContainer
                },
                content = when {
                    isUnverified -> MaterialTheme.colorScheme.onErrorContainer
                    signer.isRotated -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> semantics.onSuccessContainer
                },
                iconRes = when {
                    isUnverified -> R.drawable.ic_error
                    signer.isRotated -> null
                    else -> R.drawable.ic_shield_check
                },
            )
            StatusPill(
                text = signer.keyDescription,
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            StatusPill(
                text = signer.sigAlgorithm,
                container = MaterialTheme.colorScheme.surfaceContainer,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Issued / Expires
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Issued", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatShortDate(signer.notBefore), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Expires", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatShortDate(signer.notAfter), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        // Subject & Issuer DN
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (signer.subject == signer.issuer) "Subject & Issuer DN" else "Subject DN",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = signer.subject,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (signer.subject != signer.issuer) {
                Spacer(Modifier.height(4.dp))
                Text("Issuer DN", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = signer.issuer,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        FingerprintWell(
            label = "SHA-256 Fingerprint",
            value = signer.sha256,
            onCopy = { copyToClipboard(ctx, "SHA-256", signer.sha256, sensitive = false, showMessage = showMessage) },
        )
        FingerprintWell(
            label = "SHA-1 Fingerprint",
            value = signer.sha1,
            onCopy = { copyToClipboard(ctx, "SHA-1", signer.sha1, sensitive = false, showMessage = showMessage) },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onExportPem,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_save),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Export .pem",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilledTonalButton(
                onClick = {
                    val summary = buildString {
                        if (isUnverified) {
                            appendLine("WARNING: Signature NOT verified by Android PackageManager (raw META-INF fallback)")
                        }
                        appendLine("Signer: $title")
                        appendLine("Scheme: ${signer.schemeBadge}")
                        appendLine("Owner: ${signer.subject}")
                        appendLine("Issuer: ${signer.issuer}")
                        appendLine("Serial: ${signer.serialHex}")
                        appendLine("Key: ${signer.keyDescription} (${signer.sigAlgorithm})")
                        appendLine("Valid from: ${formatDate(signer.notBefore)}")
                        appendLine("Valid until: ${formatDate(signer.notAfter)}")
                        appendLine("SHA-256: ${signer.sha256}")
                        appendLine("SHA-1: ${signer.sha1}")
                    }
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, summary)
                    }
                    val shared = runCatching {
                        ctx.startActivity(Intent.createChooser(send, "Share signer certificate info"))
                    }.isSuccess
                    if (!shared) showMessage("No app found to share")
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Share Info",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ApkMetaTile(
    label: String,
    value: String,
    monospace: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                style = if (monospace) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun KeyRotationBanner(isV31: Boolean) {
    val semantics = LocalKeystoreToolColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = semantics.successContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_history),
                contentDescription = null,
                tint = semantics.onSuccessContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Key rotation active via APK Signature Scheme ${if (isV31) "v3.1" else "v3"}. Both current and rotated keys are listed below.",
                style = MaterialTheme.typography.bodySmall,
                color = semantics.onSuccessContainer,
            )
        }
    }
}

@Composable
private fun ApkFeatureBullet(text: String) {
    val semantics = LocalKeystoreToolColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            tint = semantics.successAccent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
