// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.launch
import spc.keystore.tool.engine.BundleWriter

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
internal fun OfflineBadge() {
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
