// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import spc.keystore.tool.engine.KeystoreEngine

/**
 * Automated screenshot capture for F-Droid (fastlane/metadata/android/en-US/images/phoneScreenshots/)
 * and README.md. Captures all 5 screens in Light Mode (1.png–5.png) and Dark Mode (6.png–10.png).
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun captureAllAppScreenshots() {
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        val outDir = File(rule.activity.getExternalFilesDir(null), "screenshots").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        // Generate a realistic demo RSA-2048 keystore off the main thread for Key Ready & Inspect shots.
        val req = KeystoreEngine.Request().apply {
            alias = "upload-release"
            commonName = "Keystore Tool"
            organization = "SPC Studio"
            country = "IN"
            validityDays = 10000
            keySize = 2048
        }
        val demoResult = KeystoreEngine.generate(req)
        val demoPw = demoResult.passwordCopy()
        val demoP12 = demoResult.p12.copyOf()
        val demoDn = demoResult.certificateInfo
            .lineSequence()
            .firstOrNull { it.startsWith("Owner: ") }
            ?.removePrefix("Owner: ")
            ?.trim()
            .orEmpty()

        try {
            // --- Light Mode (1.png – 5.png) ---

            // 1. Generate Screen (Light Mode)
            rule.runOnUiThread {
                vm.themeMode = ThemeMode.LIGHT
                vm.screen = Screen.GENERATE
                vm.showResultScreen = false
                vm.applyPreset(KeyPreset.PLAY_STORE)
                vm.commonName = "Keystore Tool"
                vm.organization = "SPC Studio"
                vm.country = "IN"
            }
            settleAndSnap(outDir, "1.png")

            // 2. Key Ready Screen (Light Mode)
            rule.runOnUiThread {
                vm.result = demoResult
                vm.resultKeySize = 2048
                vm.resultValidityDays = 10000
                vm.resultSubjectDn = demoDn
                vm.showResultScreen = true
            }
            settleAndSnap(outDir, "2.png")

            // 3. Inspect Screen — Keystore Tab (Unlocked Demo Keystore, Light Mode)
            rule.runOnUiThread {
                vm.showResultScreen = false
                vm.screen = Screen.INSPECT
                vm.inspectTab = InspectTab.KEYSTORE
                vm.loadKeystoreFile("upload-release.p12", demoP12)
                vm.inspectPassword = String(demoPw)
                vm.inspect()
            }
            rule.waitUntil(timeoutMillis = 15_000) {
                !vm.inspecting && vm.inspectEntries.isNotEmpty()
            }
            settleAndSnap(outDir, "3.png")

            // 4. Inspect Screen — Installed App Signature Inspector (Light Mode)
            rule.runOnUiThread {
                vm.inspectTab = InspectTab.INSTALLED_APP
                vm.appFilter = AppFilter.USER
                vm.appSearchQuery = ""
                vm.selectInstalledApp(rule.activity, rule.activity.packageName)
            }
            rule.waitUntil(timeoutMillis = 15_000) {
                vm.installedAppsLoaded && !vm.inspectingInstalledApp && vm.installedAppResult != null
            }
            settleAndSnap(outDir, "4.png")

            // 5. About & Security Screen (Light Mode)
            rule.onNodeWithContentDescription("About and Security").performClick()
            settleAndSnap(outDir, "5.png")

            // --- Dark Mode (6.png – 10.png) ---

            // 6. Generate Screen (Dark Mode)
            rule.onNodeWithContentDescription("Back").performClick()
            rule.runOnUiThread {
                vm.themeMode = ThemeMode.DARK
                vm.result = null // keep 6.png clean like 1.png without wiping demoResult
                vm.showResultScreen = false
                vm.screen = Screen.GENERATE
                vm.applyPreset(KeyPreset.PLAY_STORE)
                vm.commonName = "Keystore Tool"
                vm.organization = "SPC Studio"
                vm.country = "IN"
            }
            settleAndSnap(outDir, "6.png")

            // 7. Key Ready Screen (Dark Mode)
            rule.runOnUiThread {
                vm.result = demoResult
                vm.resultKeySize = 2048
                vm.resultValidityDays = 10000
                vm.resultSubjectDn = demoDn
                vm.showResultScreen = true
            }
            settleAndSnap(outDir, "7.png")

            // 8. Inspect Screen — Keystore Tab (Unlocked Demo Keystore, Dark Mode)
            rule.runOnUiThread {
                vm.showResultScreen = false
                vm.screen = Screen.INSPECT
                vm.inspectTab = InspectTab.KEYSTORE
            }
            assertTrue("Expected unlocked inspect entries for Dark Mode shot", vm.inspectEntries.isNotEmpty())
            settleAndSnap(outDir, "8.png")

            // 9. Inspect Screen — Installed App Signature Inspector (Dark Mode)
            rule.runOnUiThread {
                vm.inspectTab = InspectTab.INSTALLED_APP
            }
            assertNotNull("Expected inspected installed app result for Dark Mode shot", vm.installedAppResult)
            settleAndSnap(outDir, "9.png")

            // 10. About & Security Screen (Dark Mode)
            rule.onNodeWithContentDescription("About and Security").performClick()
            settleAndSnap(outDir, "10.png")
        } finally {
            demoPw.fill('\u0000')
            demoP12.fill(0)
            rule.runOnUiThread {
                vm.clearResult()
                vm.clearInspect()
                vm.clearApkInspect()
            }
            demoResult.wipe()
        }
    }

    private fun settleAndSnap(outDir: File, fileName: String) {
        rule.waitForIdle()
        SystemClock.sleep(600)
        rule.waitForIdle()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        assertNotNull("takeScreenshot() returned null for $fileName", bitmap)
        val outFile = File(outDir, fileName)
        FileOutputStream(outFile).use { fos ->
            assertTrue(bitmap!!.compress(Bitmap.CompressFormat.PNG, 100, fos))
        }
        bitmap!!.recycle()
    }
}
