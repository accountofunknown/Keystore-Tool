// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import spc.keystore.tool.engine.KeystoreEngine
import spc.keystore.tool.engine.KeystoreInspector
import spc.keystore.tool.engine.ValidationException

enum class Screen { GENERATE, INSPECT }

enum class InspectTab(val label: String) {
    KEYSTORE("Keystore"),
    APK_FILE("APK File"),
    INSTALLED_APP("Installed App"),
}

enum class AppFilter(val label: String) {
    USER("User Apps"),
    SYSTEM("System"),
    ALL("All"),
}

enum class KeyPreset(val label: String) {
    PLAY_STORE("Play Store Release"),
    INTERNAL_QA("Internal QA"),
    CUSTOM_BLANK("Custom Blank"),
}

/** All screen state lives here so it survives rotation. */
class MainViewModel : ViewModel() {

    var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    var screen by mutableStateOf(Screen.GENERATE)
    var inspectTab by mutableStateOf(InspectTab.KEYSTORE)
    var selectedPreset by mutableStateOf<KeyPreset?>(null)
    var showResultScreen by mutableStateOf(false)

    // ---- Generate form (all blank by default; blank optional fields use the documented defaults)
    var alias by mutableStateOf("")
    var password by mutableStateOf("")
    var commonName by mutableStateOf("")
    var organization by mutableStateOf("")
    var country by mutableStateOf("")
    var orgUnit by mutableStateOf("")
    var locality by mutableStateOf("")
    var state by mutableStateOf("")
    var validity by mutableStateOf("")
    var keySize by mutableIntStateOf(4096)
    var includePasswordInZip by mutableStateOf(false)

    var errors by mutableStateOf<Map<String, String>>(emptyMap())
    var generating by mutableStateOf(false)
    var generatingKeySize by mutableIntStateOf(4096)
    var generateError by mutableStateOf<String?>(null)
    var result by mutableStateOf<KeystoreEngine.Result?>(null)
    var resultKeySize by mutableIntStateOf(4096)
    var resultValidityDays by mutableIntStateOf(10000)
    var resultSubjectDn by mutableStateOf("")

    var savedP12 by mutableStateOf(false)
    var savedZip by mutableStateOf(false)
    var savedPassword by mutableStateOf(false)
    var savedPem by mutableStateOf(false)
    var passwordBackedUp by mutableStateOf(false)

    /** Wiping is safe only if the keystore is saved and a generated password was also kept. */
    val safeToDiscard: Boolean
        get() = hasSavedKeystore && (result?.passwordWasGenerated != true || passwordBackedUp)

    val hasSavedKeystore: Boolean
        get() = savedP12 || savedZip

    // ---- Inspect: Keystore (.p12 / .pfx)
    var inspectFileName by mutableStateOf<String?>(null)
    var inspectFileSize by mutableStateOf<Long?>(null)
    var inspectPassword by mutableStateOf("")
    var inspectEntries by mutableStateOf<List<KeystoreInspector.Entry>>(emptyList())
    var inspectBase64 by mutableStateOf<String?>(null)
    var inspectError by mutableStateOf<String?>(null)
    var inspecting by mutableStateOf(false)
    private var inspectBytes: ByteArray? = null

    // ---- Inspect: APK File (.apk)
    var apkFileName by mutableStateOf<String?>(null)
    var apkFileSize by mutableStateOf<Long?>(null)
    var apkResult by mutableStateOf<ApkInspectionResult?>(null)
    var apkError by mutableStateOf<String?>(null)
    var inspectingApk by mutableStateOf(false)
    private var apkInspectJob: Job? = null

    // ---- Inspect: Installed App
    var installedApps by mutableStateOf<List<InstalledAppSummary>>(emptyList())
    var installedAppsLoaded by mutableStateOf(false)
    var loadingInstalledApps by mutableStateOf(false)
    var appSearchQuery by mutableStateOf("")
    var appFilter by mutableStateOf(AppFilter.USER)
    var selectedPackageName by mutableStateOf<String?>(null)
    var installedAppResult by mutableStateOf<ApkInspectionResult?>(null)
    var installedAppError by mutableStateOf<String?>(null)
    var inspectingInstalledApp by mutableStateOf(false)
    private var installedAppInspectJob: Job? = null

    private var themePreferenceLoaded = false

    fun loadThemePreference(ctx: Context) {
        if (themePreferenceLoaded) return
        themePreferenceLoaded = true
        val saved = ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, null)
        if (saved != null) {
            runCatching { ThemeMode.valueOf(saved) }.getOrNull()?.let { themeMode = it }
        }
    }

    fun clearFieldError(field: String) {
        if (errors.containsKey(field)) errors = errors - field
    }

    fun toggleTheme(ctx: Context, currentlyDark: Boolean) {
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        themeMode = next
        ctx.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, next.name)
            .apply()
    }

    fun applyPreset(preset: KeyPreset) {
        if (generating) return
        selectedPreset = preset
        errors = emptyMap()
        generateError = null
        when (preset) {
            KeyPreset.PLAY_STORE -> {
                alias = "upload-release"
                keySize = 4096
                validity = "10000"
            }
            KeyPreset.INTERNAL_QA -> {
                alias = "qa-debug"
                keySize = 2048
                validity = "365"
            }
            KeyPreset.CUSTOM_BLANK -> {
                alias = ""
                password = ""
                commonName = ""
                organization = ""
                country = ""
                orgUnit = ""
                locality = ""
                state = ""
                validity = ""
                keySize = 4096
            }
        }
    }

    private fun buildValidatedRequest(): KeystoreEngine.Request? {
        val days = if (validity.isBlank()) 10000 else validity.trim().toIntOrNull()
        if (days == null) {
            errors = mapOf("validityDays" to "Validity must be a whole number of days")
            return null
        }
        val r = KeystoreEngine.Request()
        r.alias = alias
        r.password = password.toCharArray()
        r.commonName = commonName
        r.organization = organization
        r.country = country
        r.orgUnit = orgUnit
        r.locality = locality
        r.state = state
        r.validityDays = days
        r.keySize = keySize
        return try {
            KeystoreEngine.validate(r)
            errors = emptyMap()
            r
        } catch (e: ValidationException) {
            errors = mapOf(e.field to (e.message ?: "Invalid value"))
            r.password?.fill('\u0000')
            null
        }
    }

    /** Validates form inputs and populates inline field errors without modifying any active key. */
    fun validateForm(): Boolean {
        val r = buildValidatedRequest() ?: return false
        r.password?.fill('\u0000')
        return true
    }

    fun generate() {
        if (generating) return
        generateError = null
        val r = buildValidatedRequest() ?: return
        val chosenKeySize = r.keySize
        generatingKeySize = chosenKeySize
        generating = true
        val chosenValidityDays = r.validityDays
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.Default) {
                    val generated = KeystoreEngine.generate(r)
                    if (!isActive) {
                        generated.wipe()
                        throw CancellationException()
                    }
                    generated
                }
                result?.wipe()
                result = res
                resultKeySize = chosenKeySize
                resultValidityDays = chosenValidityDays
                resultSubjectDn = res.certificateInfo
                    .lineSequence()
                    .firstOrNull { it.startsWith("Owner: ") }
                    ?.removePrefix("Owner: ")
                    ?.trim()
                    .orEmpty()
                includePasswordInZip = false
                savedP12 = false
                savedZip = false
                savedPassword = false
                savedPem = false
                passwordBackedUp = false
                password = "" // the result screen shows it; no reason to keep it in the form
                showResultScreen = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                generateError = e.message ?: e.javaClass.simpleName
            } finally {
                r.password?.fill('\u0000')
                generating = false
            }
        }
    }

    fun clearResult() {
        if (generating) return
        result?.wipe()
        result = null
        resultSubjectDn = ""
        showResultScreen = false
        includePasswordInZip = false
        savedP12 = false
        savedZip = false
        savedPassword = false
        savedPem = false
        passwordBackedUp = false
    }

    // ---- Keystore Inspect

    fun loadKeystoreFile(name: String?, bytes: ByteArray) {
        if (inspecting) {
            bytes.fill(0)
            return
        }
        inspectBytes?.fill(0)
        inspectFileName = name ?: "keystore"
        inspectFileSize = bytes.size.toLong()
        inspectBytes = bytes
        inspectPassword = ""
        inspectEntries = emptyList()
        inspectBase64 = null
        inspectError = null
    }

    fun clearInspect() {
        if (inspecting) return
        inspectBytes?.fill(0)
        inspectBytes = null
        inspectFileName = null
        inspectFileSize = null
        inspectPassword = ""
        inspectEntries = emptyList()
        inspectBase64 = null
        inspectError = null
    }

    fun inspect() {
        val bytes = inspectBytes
        if (bytes == null) {
            inspectError = "Choose a .p12 / .pfx file first"
            return
        }
        if (inspecting) return
        inspectError = null
        inspecting = true
        val pw = inspectPassword.toCharArray()
        viewModelScope.launch {
            try {
                val (entries, b64) = withContext(Dispatchers.Default) {
                    val parsed = KeystoreInspector.inspect(bytes, pw)
                    parsed to if (parsed.isNotEmpty()) KeystoreInspector.toBase64(bytes) else null
                }
                inspectEntries = entries
                inspectBase64 = b64
                if (entries.isEmpty()) {
                    inspectError = "No certificates found in this file"
                } else {
                    inspectPassword = "" // no reason to keep the password in the form once unlocked
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                inspectEntries = emptyList()
                inspectBase64 = null
                inspectError = "Incorrect password or invalid PKCS12 (.p12 / .pfx) file. Check your password and try again."
            } catch (e: Exception) {
                inspectEntries = emptyList()
                inspectBase64 = null
                inspectError = e.message ?: e.javaClass.simpleName
            } finally {
                pw.fill('\u0000')
                inspecting = false
            }
        }
    }

    // ---- APK File Inspect

    fun inspectApkFile(ctx: Context, uri: Uri, name: String? = null, size: Long? = null) {
        apkInspectJob?.cancel()
        val appCtx = ctx.applicationContext
        apkFileName = name ?: "selected.apk"
        apkFileSize = size
        apkResult = null
        apkError = null
        inspectingApk = true
        apkInspectJob = viewModelScope.launch {
            try {
                val (resolvedName, resolvedSize) = if (name == null && size == null) {
                    withContext(Dispatchers.IO) { queryDisplayNameAndSize(appCtx, uri) }
                } else {
                    name to size
                }
                val finalName = resolvedName ?: "selected.apk"
                apkFileName = finalName
                if (resolvedSize != null) apkFileSize = resolvedSize
                val res = withContext(Dispatchers.IO) {
                    ApkSignatureInspector.inspectApkFile(appCtx, uri, finalName)
                }
                apkResult = res
                if (apkFileSize == null && res.fileSizeBytes != null) {
                    apkFileSize = res.fileSizeBytes
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                apkError = e.message
                    ?: "No valid v1, v2, or v3 signing blocks were found in this archive, or the APK manifest digest is corrupted."
            } finally {
                if (isActive) inspectingApk = false
            }
        }
    }

    fun clearApkInspect() {
        apkInspectJob?.cancel()
        apkInspectJob = null
        inspectingApk = false
        apkFileName = null
        apkFileSize = null
        apkResult = null
        apkError = null
    }

    // ---- Installed App Inspect

    fun ensureInstalledAppsLoaded(ctx: Context) {
        if (installedAppsLoaded || loadingInstalledApps) return
        refreshInstalledApps(ctx)
    }

    fun refreshInstalledApps(ctx: Context) {
        if (loadingInstalledApps) return
        val appCtx = ctx.applicationContext
        loadingInstalledApps = true
        installedAppError = null
        viewModelScope.launch {
            try {
                val apps = withContext(Dispatchers.IO) {
                    ApkSignatureInspector.listInstalledApps(appCtx)
                }
                installedApps = apps
                installedAppsLoaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                installedAppError = e.message ?: "Unable to list installed apps"
            } finally {
                loadingInstalledApps = false
            }
        }
    }

    fun selectInstalledApp(ctx: Context, packageName: String) {
        installedAppInspectJob?.cancel()
        val appCtx = ctx.applicationContext
        selectedPackageName = packageName
        installedAppResult = null
        installedAppError = null
        inspectingInstalledApp = true
        installedAppInspectJob = viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApkSignatureInspector.inspectInstalledApp(appCtx, packageName)
                }
                installedAppResult = res
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                installedAppError = e.message ?: "Unable to inspect signing certificate for $packageName"
            } finally {
                if (isActive) inspectingInstalledApp = false
            }
        }
    }

    override fun onCleared() {
        apkInspectJob?.cancel()
        installedAppInspectJob?.cancel()
        result?.wipe()
        password = ""
        inspectPassword = ""
        inspectBase64 = null
        inspectBytes?.fill(0)
        inspectBytes = null
        ApkSignatureInspector.clearIconCache()
        super.onCleared()
    }

    companion object {
        private const val PREFS_NAME = "keystore_tool_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}
