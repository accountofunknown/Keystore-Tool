// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import spc.keystore.tool.engine.KeystoreEngine
import spc.keystore.tool.engine.KeystoreInspector
import spc.keystore.tool.engine.ValidationException

enum class Screen { GENERATE, INSPECT }

enum class KeyPreset(val label: String) {
    PLAY_STORE("Play Store Release"),
    INTERNAL_QA("Internal QA"),
    CUSTOM_BLANK("Custom Blank"),
}

/** All screen state lives here so it survives rotation. No Android UI classes: testable on a plain JVM. */
class MainViewModel : ViewModel() {

    var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    var screen by mutableStateOf(Screen.GENERATE)
    var selectedPreset by mutableStateOf<KeyPreset?>(null)
    var showResultScreen by mutableStateOf(false)

    fun clearFieldError(field: String) {
        if (errors.containsKey(field)) errors = errors - field
    }

    fun toggleTheme(currentlyDark: Boolean) {
        themeMode = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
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

    val hasSavedKeystore: Boolean
        get() = savedP12 || savedZip

    // ---- Inspect
    var inspectFileName by mutableStateOf<String?>(null)
    var inspectFileSize by mutableStateOf<Long?>(null)
    var inspectPassword by mutableStateOf("")
    var inspectEntries by mutableStateOf<List<KeystoreInspector.Entry>>(emptyList())
    var inspectBase64 by mutableStateOf<String?>(null)
    var inspectError by mutableStateOf<String?>(null)
    var inspecting by mutableStateOf(false)
    private var inspectBytes: ByteArray? = null

    fun generate() {
        if (generating) return
        generateError = null

        val days = if (validity.isBlank()) 10000 else validity.trim().toIntOrNull()
        if (days == null) {
            errors = mapOf("validityDays" to "Validity must be a whole number of days")
            return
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

        try {
            KeystoreEngine.validate(r)
        } catch (e: ValidationException) {
            errors = mapOf(e.field to (e.message ?: "Invalid value"))
            r.password?.fill('\u0000')
            return
        }
        errors = emptyMap()
        val chosenKeySize = r.keySize
        generatingKeySize = chosenKeySize
        generating = true
        val chosenValidityDays = r.validityDays
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.Default) { KeystoreEngine.generate(r) }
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
                password = "" // the result screen shows it; no reason to keep it in the form
                showResultScreen = true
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
    }

    fun loadKeystoreFile(name: String?, bytes: ByteArray) {
        if (inspecting) return
        inspectBytes?.fill(0)
        inspectFileName = name ?: "keystore"
        inspectFileSize = bytes.size.toLong()
        inspectBytes = bytes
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

    override fun onCleared() {
        result?.wipe()
        inspectBytes?.fill(0)
        inspectBytes = null
        super.onCleared()
    }
}
