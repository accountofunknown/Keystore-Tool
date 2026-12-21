// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.content.pm.PackageManager
import android.os.PersistableBundle
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import spc.keystore.tool.engine.BundleWriter
import spc.keystore.tool.engine.KeystoreEngine
import spc.keystore.tool.engine.KeystoreInspector

@Composable
fun App(vm: MainViewModel = viewModel(), darkTheme: Boolean = false) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (showAbout) {
        AboutDialog(
            onDismiss = { showAbout = false },
            showMessage = showMessage,
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            KeystoreToolTopBar(
                darkTheme = darkTheme,
                onToggleTheme = { vm.toggleTheme(darkTheme) },
                onShowAbout = { showAbout = true },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding(),
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Screen.entries.forEachIndexed { index, s ->
                    SegmentedButton(
                        selected = vm.screen == s,
                        onClick = { vm.screen = s },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = Screen.entries.size),
                    ) {
                        Text(
                            text = if (s == Screen.GENERATE) "Generate" else "Inspect",
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            when (vm.screen) {
                Screen.GENERATE -> GenerateScreen(vm, showMessage)
                Screen.INSPECT -> InspectScreen(vm, showMessage)
            }
        }
    }
}

@Composable
private fun KeystoreToolTopBar(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onShowAbout: () -> Unit,
) {
    val semantics = LocalKeystoreToolColors.current
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Keystore Tool",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = semantics.successContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            tint = semantics.successAccent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "100% Offline",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantics.onSuccessContainer,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            if (darkTheme) R.drawable.ic_light_mode else R.drawable.ic_dark_mode,
                        ),
                        contentDescription = if (darkTheme) "Switch to light mode" else "Switch to dark mode",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(
                    onClick = onShowAbout,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_info),
                        contentDescription = "About Keystore Tool",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutDialog(
    onDismiss: () -> Unit,
    showMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var urlCopied by remember { mutableStateOf(false) }
    val repoUrl = "https://github.com/accountofunknown/Keystore-Tool"
    val versionLabel = remember(ctx) {
        runCatching {
            val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pi.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pi.versionCode.toLong()
            }
            "v${pi.versionName ?: "0.0.101"} (build $code)"
        }.getOrDefault("v0.0.101")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_key),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Keystore Tool",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = versionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "100% offline Android signing keystore generator and inspector. Zero network or storage permissions—keys stay in memory until you save them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AboutRow("Author", "Shashank Poojari")
                        AboutRow("License", "GNU GPLv3 (GPL-3.0-or-later)")
                        AboutRow("Package", "spc.keystore.tool")
                        AboutRow("Source", "accountofunknown/Keystore-Tool")
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Open-Source Libraries",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "• Bouncy Castle (MIT License)\n• AndroidX & Jetpack Compose (Apache-2.0)\n• Kotlin & Coroutines (Apache-2.0)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            copyToClipboard(ctx, "Repository URL", repoUrl, sensitive = false, showMessage = {})
                            urlCopied = true
                            scope.launch {
                                delay(2000)
                                urlCopied = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (urlCopied) "Copied!" else "Copy URL",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val opened = runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.isSuccess
                            if (!opened) showMessage("No browser app found")
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text("GitHub", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun AboutRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ------------------------------------------------------------------------------------------ Generate

@Composable
fun GenerateScreen(vm: MainViewModel, showMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    var showOptionalFields by rememberSaveable { mutableStateOf(false) }

    val hasOptionalError = listOf("orgUnit", "locality", "state", "validityDays").any { vm.errors.containsKey(it) }
    val optionalExpanded = showOptionalFields || hasOptionalError

    LaunchedEffect(vm.result) {
        if (vm.result != null) {
            delay(120)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val r = vm.result
        val includePw = vm.includePasswordInZip
        if (uri != null && r != null) {
            saveToAsync(scope, ctx, uri, showMessage, "Saved ZIP bundle", { vm.savedZip = true }) {
                BundleWriter.writeZip(r, includePw, it)
            }
        }
    }
    val p12Launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        val r = vm.result
        if (uri != null && r != null) {
            saveToAsync(scope, ctx, uri, showMessage, "Saved .p12 keystore", { vm.savedP12 = true }) {
                it.write(r.p12)
            }
        }
    }
    val pwLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val r = vm.result
        if (uri != null && r != null) {
            saveToAsync(scope, ctx, uri, showMessage, "Saved password file", { vm.savedPassword = true }) { out ->
                val b = r.passwordUtf8()
                try {
                    out.write(b)
                } finally {
                    b.fill(0)
                }
            }
        }
    }
    val pemLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pem-file")) { uri ->
        val r = vm.result
        if (uri != null && r != null) {
            saveToAsync(scope, ctx, uri, showMessage, "Saved upload certificate (.pem)", { vm.savedPem = true }) { out ->
                out.write(r.certificatePem.toByteArray(StandardCharsets.US_ASCII))
            }
        }
    }

    Column(
        modifier = Modifier
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "New Release Key",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Generated on-device with PBES2, AES-256-CBC, and HmacSHA256. Zero network permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))

                Field("Key alias *", vm.alias, { vm.alias = it }, vm.errors["alias"], imeAction = ImeAction.Next)
                PasswordField(
                    label = "Password (blank = auto-generate)",
                    value = vm.password,
                    onChange = { vm.password = it },
                    error = vm.errors["password"],
                    hint = passwordStrengthHint(vm.password),
                    imeAction = ImeAction.Next,
                )
                Field("Common name (CN) *", vm.commonName, { vm.commonName = it }, vm.errors["commonName"], imeAction = ImeAction.Next)
                Field("Organization (O) *", vm.organization, { vm.organization = it }, vm.errors["organization"], imeAction = ImeAction.Next)
                Field(
                    label = "Country code (C) *",
                    value = vm.country,
                    onChange = { vm.country = it.uppercase(Locale.US) },
                    error = vm.errors["country"],
                    hint = "2-letter ISO code, e.g. IN or US",
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = if (optionalExpanded) ImeAction.Next else ImeAction.Done,
                )

                TextButton(
                    onClick = { showOptionalFields = !optionalExpanded },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (optionalExpanded) {
                            "Hide optional fields (OU, City, State, Validity)"
                        } else {
                            "Show optional fields (OU, City, State, Validity)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                AnimatedVisibility(visible = optionalExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Field("Organizational unit (OU)", vm.orgUnit, { vm.orgUnit = it }, vm.errors["orgUnit"], imeAction = ImeAction.Next)
                        Field("City (L)", vm.locality, { vm.locality = it }, vm.errors["locality"], imeAction = ImeAction.Next)
                        Field("State (ST)", vm.state, { vm.state = it }, vm.errors["state"], imeAction = ImeAction.Next)
                        Field(
                            label = "Validity in days",
                            value = vm.validity,
                            onChange = { vm.validity = it },
                            error = vm.errors["validityDays"],
                            keyboard = KeyboardType.Number,
                            hint = "Blank = 10000 days (~27 years)",
                            imeAction = ImeAction.Done,
                        )
                    }
                }

                Text(
                    text = "RSA Key Size",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                val sizes = listOf(2048, 3072, 4096)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    sizes.forEachIndexed { index, size ->
                        SegmentedButton(
                            selected = vm.keySize == size,
                            onClick = { vm.keySize = size },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = sizes.size),
                        ) {
                            Text("$size", fontWeight = if (vm.keySize == size) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Button(
                    onClick = { vm.generate() },
                    enabled = !vm.generating,
                    shape = RoundedCornerShape(16.dp),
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
                        Text("Generating RSA-${vm.keySize}…", style = MaterialTheme.typography.titleSmall)
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_key),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Key", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (vm.generating) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )
                    Text(
                        text = "RSA-4096 can take 30 seconds or more on some phones. Keep this screen open.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                vm.generateError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }

        vm.result?.let { r ->
            ResultCard(
                r = r,
                hasSavedKeystore = vm.hasSavedKeystore,
                savedP12 = vm.savedP12,
                savedZip = vm.savedZip,
                includePasswordInZip = vm.includePasswordInZip,
                onIncludePasswordInZipChange = { vm.includePasswordInZip = it },
                onSaveZip = { val a = sanitizeAlias(r.alias); zipLauncher.launch(if (a.isNotEmpty()) "$a-bundle.zip" else "keystore-bundle.zip") },
                onSaveP12 = { val a = sanitizeAlias(r.alias); p12Launcher.launch(if (a.isNotEmpty()) "$a.p12" else "release.p12") },
                onSavePassword = { val a = sanitizeAlias(r.alias); pwLauncher.launch(if (a.isNotEmpty()) "$a-password.txt" else "KEYSTORE_PASSWORD.txt") },
                onSavePem = { val a = sanitizeAlias(r.alias); pemLauncher.launch(if (a.isNotEmpty()) "$a-upload-cert.pem" else "upload_certificate.pem") },
                onClear = {
                    vm.clearResult()
                    showMessage("Key wiped from memory")
                },
                showMessage = showMessage,
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ResultCard(
    r: KeystoreEngine.Result,
    hasSavedKeystore: Boolean,
    savedP12: Boolean,
    savedZip: Boolean,
    includePasswordInZip: Boolean,
    onIncludePasswordInZipChange: (Boolean) -> Unit,
    onSaveZip: () -> Unit,
    onSaveP12: () -> Unit,
    onSavePassword: () -> Unit,
    onSavePem: () -> Unit,
    onClear: () -> Unit,
    showMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val semantics = LocalKeystoreToolColors.current
    var showPassword by remember(r) { mutableStateOf(false) }
    var confirmWipeDialog by remember(r) { mutableStateOf(false) }

    if (confirmWipeDialog) {
        AlertDialog(
            onDismissRequest = { confirmWipeDialog = false },
            title = { Text("Key not saved yet") },
            text = {
                Text("This keystore exists only in memory and has not been saved as a .p12 or ZIP file. Wiping it will permanently destroy it.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmWipeDialog = false
                        onClear()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Wipe anyway") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipeDialog = false }) { Text("Cancel") }
            },
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Success Banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = semantics.successContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = null,
                        tint = semantics.successAccent,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Key Generated Successfully",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = semantics.onSuccessContainer,
                        )
                        Text(
                            text = "Alias: ${r.alias} · In memory only until saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantics.onSuccessContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            // Status Badges
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasSavedKeystore) {
                    StatusPill(
                        text = if (savedP12 && savedZip) "Saved (.p12 & ZIP)" else if (savedP12) "Saved .p12" else "Saved ZIP",
                        container = semantics.successContainer,
                        content = semantics.onSuccessContainer,
                        iconRes = R.drawable.ic_check,
                    )
                } else {
                    StatusPill(
                        text = "Not saved yet",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                StatusPill(
                    text = "PKCS12 · AES-256",
                    container = MaterialTheme.colorScheme.surfaceContainerHigh,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Fingerprints
            MonoCopyBox(
                label = "SHA-256",
                value = r.sha256,
                onCopy = { copyToClipboard(ctx, "SHA-256", r.sha256, sensitive = false, showMessage = showMessage) },
            )
            MonoCopyBox(
                label = "SHA-1",
                value = r.sha1,
                onCopy = { copyToClipboard(ctx, "SHA-1", r.sha1, sensitive = false, showMessage = showMessage) },
            )

            // Password Box
            Surface(
                shape = RoundedCornerShape(14.dp),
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
                            style = MaterialTheme.typography.labelMedium,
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
                            modifier = Modifier.size(20.dp),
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
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Text(
                text = "Store the keystore and its password in separate places.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Primary Export Action: Save .p12
            Button(
                onClick = onSaveP12,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(
                    painter = painterResource(if (savedP12) R.drawable.ic_check else R.drawable.ic_save),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (savedP12) "Save .p12 Keystore Again" else "Save .p12 Keystore",
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Secondary Primary Action: Save ZIP Bundle + Switch
            FilledTonalButton(
                onClick = onSaveZip,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    painter = painterResource(if (savedZip) R.drawable.ic_check else R.drawable.ic_archive),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (includePasswordInZip) "Save ZIP (Keystore + Info + Password)" else "Save ZIP Bundle (No Password)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Include password in ZIP",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = includePasswordInZip, onCheckedChange = onIncludePasswordInZipChange)
            }

            // 2x2 Secondary Export Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactExportButton(
                    label = "Save Password",
                    iconRes = R.drawable.ic_doc,
                    onClick = onSavePassword,
                    modifier = Modifier.weight(1f),
                )
                CompactExportButton(
                    label = "Copy Base64",
                    iconRes = R.drawable.ic_copy,
                    onClick = { copyToClipboard(ctx, "Keystore Base64", r.base64(), sensitive = true, showMessage = showMessage) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactExportButton(
                    label = "Export .pem",
                    iconRes = R.drawable.ic_doc,
                    onClick = onSavePem,
                    modifier = Modifier.weight(1f),
                )
                CompactExportButton(
                    label = "Share Cert Info",
                    iconRes = R.drawable.ic_share,
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, r.certificateInfo)
                        }
                        val shared = runCatching {
                            ctx.startActivity(Intent.createChooser(send, "Share certificate info"))
                        }.isSuccess
                        if (!shared) showMessage("No app found to share")
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedButton(
                onClick = {
                    copyToClipboard(
                        ctx,
                        "Gradle / CI config",
                        gradleCiSnippet(r.alias),
                        sensitive = false,
                        showMessage = showMessage,
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_copy),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Copy Gradle / CI Signing Config", style = MaterialTheme.typography.labelLarge)
            }

            // Destructive Wipe
            TextButton(
                onClick = {
                    if (hasSavedKeystore) onClear() else confirmWipeDialog = true
                },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Wipe from memory")
            }
        }
    }
}

@Composable
private fun CompactExportButton(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier = modifier.height(44.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ------------------------------------------------------------------------------------------ Inspect

@Composable
fun InspectScreen(vm: MainViewModel, showMessage: (String) -> Unit) {
    val ctx = LocalContext.current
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
                        displayName(ctx, uri) to b
                    }
                    vm.loadKeystoreFile(name, bytes)
                } catch (e: Exception) {
                    vm.inspectError = e.message ?: "Cannot read the file"
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Inspect a Keystore",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Open a .p12 or .pfx file (from Keystore Tool, keytool, or Android Studio) to verify its certificate, expiry, and fingerprints. Private keys are never shown.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FilledTonalButton(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_doc),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = vm.inspectFileName ?: "Choose .p12 / .pfx file",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                PasswordField(
                    label = "Keystore password",
                    value = vm.inspectPassword,
                    onChange = { vm.inspectPassword = it },
                    error = null,
                    imeAction = ImeAction.Done,
                    onDone = { if (vm.inspectFileName != null && !vm.inspecting) vm.inspect() },
                )

                Button(
                    onClick = { vm.inspect() },
                    enabled = vm.inspectFileName != null && !vm.inspecting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (vm.inspecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Inspecting…")
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield_check),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Inspect Keystore", fontWeight = FontWeight.SemiBold)
                    }
                }

                vm.inspectError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                vm.inspectBase64?.let { b64 ->
                    OutlinedButton(
                        onClick = { copyToClipboard(ctx, "Keystore Base64", b64, sensitive = true, showMessage = showMessage) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Copy Keystore as Base64 (CI Secret)")
                    }
                }
            }
        }

        vm.inspectEntries.forEach { entry ->
            EntryCard(
                e = entry,
                onExportPem = {
                    pendingPem = entry.certificatePem
                    val safeAlias = sanitizeAlias(entry.alias)
                    inspectPemLauncher.launch(if (safeAlias.isNotEmpty()) "$safeAlias-upload-cert.pem" else "upload_certificate.pem")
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
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Clear inspected file")
            }
        }

        Spacer(Modifier.height(12.dp))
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
    val now = Date()
    val expired = e.notAfter.before(now)
    val notYetValid = e.notBefore.after(now)
    val daysLeft = (e.notAfter.time - now.time) / 86_400_000L
    val statusText = when {
        expired -> "EXPIRED"
        notYetValid -> "NOT YET VALID"
        else -> "Valid · $daysLeft days left"
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = e.alias,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                val invalidDate = expired || notYetValid
                StatusPill(
                    text = when {
                        expired -> "EXPIRED"
                        notYetValid -> "Not yet valid"
                        else -> "Valid"
                    },
                    container = if (invalidDate) MaterialTheme.colorScheme.errorContainer else semantics.successContainer,
                    content = if (invalidDate) MaterialTheme.colorScheme.onErrorContainer else semantics.onSuccessContainer,
                    iconRes = if (invalidDate) null else R.drawable.ic_check,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(
                    text = if (e.isKeyEntry) "Private Key + Cert" else "Certificate Only",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                StatusPill(
                    text = e.keyDescription,
                    container = MaterialTheme.colorScheme.surfaceContainerHigh,
                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val macLabel = when {
                e.usesModernMac -> "Modern ${e.macAlgorithm} MAC"
                e.macAlgorithm == "SHA-1" -> "Legacy SHA-1 MAC"
                else -> "MAC: ${e.macAlgorithm}"
            }
            StatusPill(
                text = macLabel,
                container = if (e.usesModernMac) semantics.successContainer else MaterialTheme.colorScheme.errorContainer,
                content = if (e.usesModernMac) semantics.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                iconRes = if (e.usesModernMac) R.drawable.ic_shield_check else null,
            )

            if (e.isKeyEntry && !e.keyUnlocksWithStorePassword) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "The private key did not unlock with this password (it may use a different key password).",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (e.isKeyEntry && e.notAfter.time < PLAY_MIN_EXPIRY) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Google Play requires a signing key valid past 22 Oct 2033.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            InfoRow("Owner", e.subject)
            InfoRow("Issuer", e.issuer)
            InfoRow("Signature", e.sigAlgorithm)
            InfoRow("Valid from", formatDate(e.notBefore))
            InfoRow("Valid until", "${formatDate(e.notAfter)} ($statusText)")

            MonoCopyBox(
                label = "SHA-256",
                value = e.sha256,
                onCopy = { copyToClipboard(ctx, "SHA-256", e.sha256, sensitive = false, showMessage = showMessage) },
            )
            MonoCopyBox(
                label = "SHA-1",
                value = e.sha1,
                onCopy = { copyToClipboard(ctx, "SHA-1", e.sha1, sensitive = false, showMessage = showMessage) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactExportButton(
                    label = "Export .pem",
                    iconRes = R.drawable.ic_doc,
                    onClick = onExportPem,
                    modifier = Modifier.weight(1f),
                )
                CompactExportButton(
                    label = "Share Cert Info",
                    iconRes = R.drawable.ic_share,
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
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, summary)
                        }
                        val shared = runCatching {
                            ctx.startActivity(Intent.createChooser(send, "Share certificate info"))
                        }.isSuccess
                        if (!shared) showMessage("No app found to share")
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ shared bits

@Composable
private fun StatusPill(
    text: String,
    container: Color,
    content: Color,
    iconRes: Int? = null,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                fontWeight = FontWeight.Medium,
                color = content,
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MonoCopyBox(label: String, value: String, onCopy: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(
                    painter = painterResource(R.drawable.ic_copy),
                    contentDescription = "Copy $label",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    error: String?,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    hint: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: hint)?.let { msg -> { Text(msg) } },
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = capitalization,
            imeAction = imeAction,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    error: String?,
    hint: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: hint)?.let { msg -> { Text(msg) } },
        shape = RoundedCornerShape(14.dp),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(
                    painter = painterResource(if (show) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                    contentDescription = if (show) "Hide password" else "Show password",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

private val PLAY_MIN_EXPIRY: Long = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
    clear()
    set(2033, Calendar.OCTOBER, 22)
}.timeInMillis

private fun formatDate(d: Date): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(d)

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
private fun copyToClipboard(
    ctx: Context,
    label: String,
    text: String,
    sensitive: Boolean,
    showMessage: (String) -> Unit,
) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) {
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
    cm.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) {
        showMessage("$label copied")
    }
}

private fun displayName(ctx: Context, uri: Uri): String? =
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }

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

private fun passwordStrengthHint(password: String): String {
    if (password.isEmpty()) return "Blank = auto-generate 128-bit random password"
    if (password.length < 8) return "Too short (minimum 8 printable ASCII characters)"
    var classes = 0
    if (password.any { it.isLowerCase() }) classes++
    if (password.any { it.isUpperCase() }) classes++
    if (password.any { it.isDigit() }) classes++
    if (password.any { !it.isLetterOrDigit() }) classes++
    return when {
        password.length >= 16 && classes >= 3 -> "Strength: Strong"
        password.length >= 12 && classes >= 2 -> "Strength: Good"
        else -> "Strength: Fair (12+ chars with mixed types recommended)"
    }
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

private fun sanitizeAlias(raw: String): String = BundleWriter.sanitizeAlias(raw)
