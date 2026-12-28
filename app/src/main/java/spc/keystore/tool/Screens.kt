// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import spc.keystore.tool.engine.BundleWriter
import spc.keystore.tool.engine.KeystoreEngine
import spc.keystore.tool.engine.KeystoreInspector

private enum class ResultSnippetTab(val label: String) {
    BASE64("Base64"),
    GRADLE_CI("Gradle CI"),
    FINGERPRINTS("SHA-256"),
}

@Composable
fun App(vm: MainViewModel = viewModel(), darkTheme: Boolean = false) {
    val ctx = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAbout by rememberSaveable { mutableStateOf(false) }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val active = vm.result
        if (active == null) {
            handleLostKeyExport(scope, ctx, uri, showMessage)
            return@rememberLauncherForActivityResult
        }
        val includePw = vm.includePasswordInZip
        val safeAlias = BundleWriter.sanitizeAlias(active.alias)
        val zipName = if (safeAlias.isNotEmpty()) "$safeAlias-bundle.zip" else "keystore-bundle.zip"
        saveToAsync(scope, ctx, uri, showMessage, "Saved $zipName", { vm.savedZip = true; if (includePw) vm.passwordBackedUp = true }) {
            BundleWriter.writeZip(active, includePw, it)
        }
    }
    val p12Launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val active = vm.result
        if (active == null) {
            handleLostKeyExport(scope, ctx, uri, showMessage)
            return@rememberLauncherForActivityResult
        }
        val safeAlias = BundleWriter.sanitizeAlias(active.alias)
        val p12Name = if (safeAlias.isNotEmpty()) "$safeAlias.p12" else "release.p12"
        saveToAsync(scope, ctx, uri, showMessage, "Saved $p12Name", { vm.savedP12 = true }) {
            it.write(active.p12)
        }
    }
    val pwLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val active = vm.result
        if (active == null) {
            handleLostKeyExport(scope, ctx, uri, showMessage)
            return@rememberLauncherForActivityResult
        }
        val safeAlias = BundleWriter.sanitizeAlias(active.alias)
        val pwName = if (safeAlias.isNotEmpty()) "$safeAlias-password.txt" else "KEYSTORE_PASSWORD.txt"
        saveToAsync(scope, ctx, uri, showMessage, "Saved $pwName", { vm.savedPassword = true; vm.passwordBackedUp = true }) { out ->
            val b = active.passwordUtf8()
            try {
                out.write(b)
            } finally {
                b.fill(0)
            }
        }
    }
    val pemLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pem-file")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val active = vm.result
        if (active == null) {
            handleLostKeyExport(scope, ctx, uri, showMessage)
            return@rememberLauncherForActivityResult
        }
        val safeAlias = BundleWriter.sanitizeAlias(active.alias)
        val pemName = if (safeAlias.isNotEmpty()) "$safeAlias-upload-cert.pem" else "upload_certificate.pem"
        saveToAsync(scope, ctx, uri, showMessage, "Saved $pemName", { vm.savedPem = true }) { out ->
            out.write(active.certificatePem.toByteArray(StandardCharsets.US_ASCII))
        }
    }

    val activeResult = vm.result
    val showingResult = !showAbout && vm.showResultScreen && activeResult != null

    BackHandler(enabled = showAbout || showingResult) {
        if (showAbout) {
            showAbout = false
        } else if (showingResult) {
            vm.showResultScreen = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
        topBar = {
            when {
                showAbout -> AboutTopBar(onBack = { showAbout = false })
                showingResult -> KeyReadyTopBar(
                    onBack = { vm.showResultScreen = false },
                    safeToDiscard = vm.safeToDiscard,
                    onWipeConfirmed = {
                        vm.clearResult()
                        showMessage("Key wiped from memory")
                    },
                )
                else -> MainTopBar(
                    darkTheme = darkTheme,
                    onToggleTheme = { vm.toggleTheme(ctx, darkTheme) },
                    onShowAbout = { showAbout = true },
                )
            }
        },
        bottomBar = {
            if (!showAbout && !showingResult) {
                val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                if (!imeVisible) {
                    KeystoreBottomBar(
                        selected = vm.screen,
                        onSelect = { vm.screen = it },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
            ) {
                when {
                    showAbout -> AboutScreen(showMessage = showMessage)
                    showingResult && activeResult != null -> KeyReadyScreen(
                        vm = vm,
                        r = activeResult,
                        onSaveZip = { zipLauncher.launch(it) },
                        onSaveP12 = { p12Launcher.launch(it) },
                        onSavePassword = { pwLauncher.launch(it) },
                        onSavePem = { pemLauncher.launch(it) },
                        showMessage = showMessage,
                    )
                    vm.screen == Screen.GENERATE -> GenerateScreen(
                        vm = vm,
                        onOpenResult = { vm.showResultScreen = true },
                    )
                    else -> InspectScreen(vm = vm, showMessage = showMessage)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ Top & Bottom Bars

@Composable
private fun MainTopBar(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onShowAbout: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_brand_logo),
                        contentDescription = "Keystore Tool logo",
                        modifier = Modifier.size(44.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Keystore Tool",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        OfflineBadge()
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                painter = painterResource(
                                    if (darkTheme) R.drawable.ic_light_mode else R.drawable.ic_dark_mode,
                                ),
                                contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        IconButton(onClick = onShowAbout) {
                            Icon(
                                painter = painterResource(R.drawable.ic_info),
                                contentDescription = "About and Security",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    }
}

@Composable
private fun KeyReadyTopBar(
    onBack: () -> Unit,
    safeToDiscard: Boolean,
    onWipeConfirmed: () -> Unit,
) {
    var confirmWipe by remember { mutableStateOf(false) }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Backup incomplete") },
            text = {
                Text("Save the .p12 or ZIP bundle, and keep the password if it was auto-generated. Wiping now can make this key permanently unusable.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmWipe = false
                        onWipeConfirmed()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Wipe anyway") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text("Cancel") }
            },
        )
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        text = "Key Ready",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            if (safeToDiscard) onWipeConfirmed() else confirmWipe = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Wipe Key",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    }
}

@Composable
private fun AboutTopBar(onBack: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "About & Security",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    OfflineBadge()
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    }
}

@Composable
private fun OfflineBadge() {
    val semantics = LocalKeystoreToolColors.current
    Surface(
        shape = CircleShape,
        color = semantics.successContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shield_check),
                contentDescription = null,
                tint = semantics.successAccent,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = "100% Offline",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                ),
                color = semantics.onSuccessContainer,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun KeystoreBottomBar(
    selected: Screen,
    onSelect: (Screen) -> Unit,
) {
    Surface(color = LocalKeystoreToolColors.current.cardSurface) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BottomNavItem(
                    label = "Generate",
                    iconRes = R.drawable.ic_key,
                    selected = selected == Screen.GENERATE,
                    onClick = { onSelect(Screen.GENERATE) },
                    modifier = Modifier.weight(1f),
                )
                BottomNavItem(
                    label = "Inspect",
                    iconRes = R.drawable.ic_shield_check,
                    selected = selected == Screen.INSPECT,
                    onClick = { onSelect(Screen.INSPECT) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = CircleShape,
        color = bg,
        modifier = modifier
            .clip(CircleShape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
            )
        }
    }
}

// ------------------------------------------------------------------------------------------ Screen 1: Generate

@Composable
private fun GenerateScreen(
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

    val sanitizedAlias = BundleWriter.sanitizeAlias(vm.alias)
    val previewFileName = if (sanitizedAlias.isNotEmpty()) "$sanitizedAlias.p12" else "release.p12"
    val strength = evaluatePasswordStrength(vm.password)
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
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Key & Password",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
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
                    .clickable { showOptionalFields = !optionalExpanded }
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

// ------------------------------------------------------------------------------------------ Screen 2: Key Ready

@Composable
private fun KeyReadyScreen(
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

@Composable
private fun InspectScreen(vm: MainViewModel, showMessage: (String) -> Unit) {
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
                    .clickable(enabled = !vm.inspecting) { picker.launch(arrayOf("*/*")) },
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
                modifier = Modifier.weight(1f),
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

// ------------------------------------------------------------------------------------------ Screen 4: About & Security

@Composable
private fun AboutScreen(showMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var urlCopied by remember { mutableStateOf(false) }
    var copyResetJob by remember { mutableStateOf<Job?>(null) }
    val repoUrl = "https://github.com/accountofunknown/Keystore-Tool"

    val displayVersion = if (BuildConfig.ALLOW_SCREENSHOTS) {
        BuildConfig.VERSION_NAME.substringBefore("-debug")
    } else {
        BuildConfig.VERSION_NAME
    }
    val versionText = "v$displayVersion · ${BuildConfig.APPLICATION_ID}"

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Brand Hero Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_brand_logo),
                contentDescription = "Keystore Tool logo",
                modifier = Modifier.size(48.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Keystore Tool",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = versionText,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Security Guarantees Card
        CardShell {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Security Guarantees",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Built for zero-trust release key generation and offline APK signature inspection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SecurityGuaranteeRow(
                iconRes = R.drawable.ic_wifi_off,
                title = "Zero Network Permissions",
                description = "CI fails immediately if INTERNET is ever detected in the APK manifest.",
            )
            SecurityGuaranteeRow(
                iconRes = R.drawable.ic_screenshot_off,
                title = "Screen Capture Protection",
                description = "FLAG_SECURE blocks screenshots, recordings, and recents thumbnails.",
            )
            SecurityGuaranteeRow(
                iconRes = R.drawable.ic_cloud_off,
                title = "No Cloud Backup Leakage",
                description = "Keys live in memory until explicitly saved via Storage Access Framework.",
            )
            SecurityGuaranteeRow(
                iconRes = R.drawable.ic_android,
                title = "On-Device APK & App Inspection",
                description = "No storage permission. QUERY_ALL_PACKAGES is used locally to inspect app signatures.",
            )
        }

        // Project & Libraries Card
        CardShell {
            Text(
                text = "Project & Libraries",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            AboutDetailRow("Author", "Shashank Poojari")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            AboutDetailRow("License", "GNU GPLv3")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            AboutDetailRow("Crypto Engine", "Bouncy Castle 1.87", monospace = true)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Open-Source Stack",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Bouncy Castle (MIT) · AndroidX & Jetpack Compose (Apache-2.0) · Kotlin & Coroutines (Apache-2.0)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Bottom 2-button action bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    copyToClipboard(ctx, "Repository URL", repoUrl, sensitive = false, showMessage = {})
                    urlCopied = true
                    copyResetJob?.cancel()
                    copyResetJob = scope.launch {
                        delay(2000)
                        urlCopied = false
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(
                    painter = painterResource(if (urlCopied) R.drawable.ic_check else R.drawable.ic_copy),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (urlCopied) "Copied!" else "Copy URL", style = MaterialTheme.typography.labelLarge)
            }
            Button(
                onClick = {
                    val opened = runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.isSuccess
                    if (!opened) showMessage("No browser app found")
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_code),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("GitHub", style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SecurityGuaranteeRow(
    iconRes: Int,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutDetailRow(
    label: String,
    value: String,
    monospace: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ------------------------------------------------------------------------------------------ Reusable Components

@Composable
internal fun CardShell(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = LocalKeystoreToolColors.current.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun StatusPill(
    text: String,
    container: Color,
    content: Color,
    iconRes: Int? = null,
) {
    Surface(
        shape = CircleShape,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CertificateValidityPill(
    notBefore: Date,
    notAfter: Date,
) {
    val semantics = LocalKeystoreToolColors.current
    val now = remember(notBefore, notAfter) { Date() }
    val expired = notAfter.before(now)
    val notYetValid = notBefore.after(now)
    val invalidDate = expired || notYetValid
    val daysLeft = ((notAfter.time - now.time) / 86_400_000L).coerceAtLeast(0L)
    val daysFormatted = remember(daysLeft) { NumberFormat.getIntegerInstance(Locale.US).format(daysLeft) }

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

@Composable
internal fun CertificateDetailsSection(
    notBefore: Date,
    notAfter: Date,
    subject: String,
    issuer: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Issued", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatShortDate(notBefore), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Expires", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatShortDate(notAfter), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = if (subject == issuer) "Subject & Issuer DN" else "Subject DN",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = subject,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (subject != issuer) {
            Spacer(Modifier.height(4.dp))
            Text("Issuer DN", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = issuer,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
internal fun ErrorBanner(title: String, message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
internal fun FingerprintWell(
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onCopy)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_copy),
                        contentDescription = "Copy $label",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                text = value,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LabeledInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    error: String? = null,
    helper: String? = null,
    enabled: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    autoCorrectEnabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Next,
) {
    val focusManager = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            enabled = enabled,
            placeholder = {
                Text(
                    text = placeholder,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            singleLine = true,
            isError = error != null,
            supportingText = (error ?: helper)?.let { msg -> { Text(msg) } },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = LocalKeystoreToolColors.current.inputSurface,
                unfocusedContainerColor = LocalKeystoreToolColors.current.inputSurface,
                disabledContainerColor = LocalKeystoreToolColors.current.inputSurface,
                errorContainerColor = LocalKeystoreToolColors.current.inputSurface,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboard,
                capitalization = capitalization,
                autoCorrectEnabled = autoCorrectEnabled,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(
                onDone = { focusManager.clearFocus() },
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PasswordInput(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    error: String? = null,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
) {
    var show by remember { mutableStateOf(false) }
    val hasError = error != null
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        placeholder = {
            Text(
                text = placeholder,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        singleLine = true,
        isError = hasError,
        supportingText = error?.takeIf { it.isNotEmpty() }?.let { msg -> { Text(msg) } },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = LocalKeystoreToolColors.current.inputSurface,
            unfocusedContainerColor = LocalKeystoreToolColors.current.inputSurface,
            disabledContainerColor = LocalKeystoreToolColors.current.inputSurface,
            errorContainerColor = LocalKeystoreToolColors.current.inputSurface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon = {
            IconButton(onClick = { show = !show }, enabled = enabled) {
                Icon(
                    painter = painterResource(if (show) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                    contentDescription = if (show) "Hide password" else "Show password",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

// ------------------------------------------------------------------------------------------ Helpers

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

private val PLAY_MIN_EXPIRY: Long = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
    clear()
    set(2033, Calendar.OCTOBER, 22)
}.timeInMillis

private val OPTIONAL_FORM_FIELDS = setOf("orgUnit", "locality", "state", "validityDays")
private val RSA_KEY_SIZES = listOf(2048, 3072, 4096)

private val UTC_FULL_DATE_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
}

private val UTC_SHORT_DATE_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("MMM dd, yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
}

internal fun formatDate(d: Date): String = UTC_FULL_DATE_FORMAT.get()!!.format(d)

internal fun formatShortDate(d: Date): String = UTC_SHORT_DATE_FORMAT.get()!!.format(d)

internal fun sharePlainText(
    ctx: Context,
    text: String,
    chooserTitle: String,
    showMessage: (String) -> Unit,
) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val shared = runCatching {
        ctx.startActivity(Intent.createChooser(send, chooserTitle))
    }.isSuccess
    if (!shared) showMessage("No app found to share")
}

internal fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun handleLostKeyExport(
    scope: CoroutineScope,
    ctx: Context,
    uri: Uri,
    showMessage: (String) -> Unit,
) {
    scope.launch {
        val deleted = withContext(Dispatchers.IO) {
            runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, uri) }.getOrDefault(false)
        }
        showMessage(
            if (deleted) {
                "App closed while file picker was open — key was cleared from memory. Generate and save again."
            } else {
                "App closed while file picker was open — key was cleared from memory. Remove the empty file, then generate and save again."
            },
        )
    }
}

private fun saveToAsync(
    scope: CoroutineScope,
    ctx: Context,
    uri: Uri,
    showMessage: (String) -> Unit,
    successMessage: String,
    onSuccess: () -> Unit = {},
    write: (OutputStream) -> Unit,
) {
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                val out = runCatching { ctx.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                    ?: ctx.contentResolver.openOutputStream(uri)
                    ?: throw IOException("Cannot open the chosen file")
                out.use(write)
            }
            onSuccess()
            showMessage(successMessage)
        } catch (e: Exception) {
            showMessage("Save failed: ${e.message ?: "Unknown error"}")
        }
    }
}

/** Marks the clip as sensitive so Android 13+ hides it from the clipboard preview. */
internal fun copyToClipboard(
    ctx: Context,
    label: String,
    text: String,
    sensitive: Boolean,
    showMessage: (String) -> Unit,
    alwaysNotifyMessage: String? = null,
) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) {
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
    cm.setPrimaryClip(clip)
    if (alwaysNotifyMessage != null) {
        showMessage(alwaysNotifyMessage)
    } else if (Build.VERSION.SDK_INT < 33) {
        showMessage("$label copied")
    }
}

internal fun queryDisplayNameAndSize(ctx: Context, uri: Uri): Pair<String?, Long?> = runCatching {
    ctx.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
    )?.use { c ->
        if (c.moveToFirst()) {
            val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
            val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null
            val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx).takeIf { it >= 0L } else null
            name to size
        } else {
            null to null
        }
    } ?: (null to null)
}.getOrDefault(null to null)

/** Keystores are a few KB; refuse anything big so picking the wrong file cannot exhaust memory. */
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
