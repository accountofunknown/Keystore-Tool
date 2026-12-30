// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ApkSignatureInspectorTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun detectsV1AndApkSigningBlockV2V3V31WhenEocdOffsetIsNonZero() {
        val apk = buildSyntheticApk(
            entries = mapOf(
                "AndroidManifest.xml" to "manifest".toByteArray(),
                "META-INF/CERT.RSA" to "dummy-cms".toByteArray(),
            ),
            blockIds = listOf(0x7109871a, 0xf05368c0.toInt(), 0x1b93ad61),
        )

        val schemes = ApkSignatureInspector.detectSchemes(apk)

        assertTrue(schemes.hasV1, "Expected v1 JAR signature")
        assertTrue(schemes.hasV2, "Expected v2 APK Signing Block")
        assertTrue(schemes.hasV3, "Expected v3 APK Signing Block")
        assertTrue(schemes.hasV31, "Expected v3.1 APK Signing Block")
        assertEquals("Schemes present: v1 + v2 + v3 + v3.1", schemes.primaryBadgeLabel())
    }

    @Test
    fun ignoresNestedMetaInfSubdirectoryForV1Detection() {
        val apk = buildSyntheticApk(
            entries = mapOf(
                "AndroidManifest.xml" to "manifest".toByteArray(),
                "META-INF/nested/FAKE.RSA" to "not-a-v1-sig".toByteArray(),
            ),
            blockIds = listOf(0x7109871a),
        )

        val schemes = ApkSignatureInspector.detectSchemes(apk)

        assertFalse(schemes.hasV1, "Nested META-INF/nested/*.RSA must not trigger v1")
        assertTrue(schemes.hasV2, "Expected v2 APK Signing Block")
        assertFalse(schemes.hasV3)
        assertFalse(schemes.hasV31)
        assertEquals("Schemes present: v2", schemes.primaryBadgeLabel())
    }

    @Test
    fun emptySchemesAreNotLabelledVerified() {
        assertEquals("Schemes unknown", ApkSignSchemes().primaryBadgeLabel())
    }

    @Test
    fun detectsV1OnlyApkWithoutSigningBlock() {
        val rawZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write("manifest".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("META-INF/CERT.RSA"))
                zos.write("dummy-cms".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        val apk = tempDir.resolve("v1-only.apk").toFile().apply { writeBytes(rawZip) }

        val schemes = ApkSignatureInspector.detectSchemes(apk)

        assertTrue(schemes.hasV1)
        assertFalse(schemes.hasV2)
        assertFalse(schemes.hasV3)
        assertFalse(schemes.hasV31)
        assertEquals("Schemes present: v1 (JAR)", schemes.primaryBadgeLabel())
    }

    @Test
    fun rejectsMalformedSigningBlockWithCorruptSecondPair() {
        val pairsOut = ByteArrayOutputStream().apply {
            // Valid v2 pair
            write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putLong(8L).putInt(0x7109871a).array())
            write(ByteArray(4) { 0x2A })
            // Corrupt second pair claiming length larger than remaining block
            write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putLong(9999L).putInt(0xf05368c0.toInt()).array())
            write(ByteArray(4) { 0x11 })
        }.toByteArray()
        val apk = buildSyntheticApkWithRawPairs(
            entries = mapOf("AndroidManifest.xml" to "manifest".toByteArray()),
            pairsBytes = pairsOut,
        )

        val schemes = ApkSignatureInspector.detectSchemes(apk)

        assertFalse(schemes.hasV2, "Malformed signing block must not retain earlier parsed v2 ID")
        assertFalse(schemes.hasV3, "Corrupt v3 pair must not be reported")
    }

    @Test
    fun rejectsSigningBlockWithTrailingBytes() {
        val pairsOut = ByteArrayOutputStream().apply {
            // Valid v2 pair followed by 4 stray trailing bytes (< 12-byte pair header)
            write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putLong(8L).putInt(0x7109871a).array())
            write(ByteArray(4) { 0x2A })
            write(ByteArray(4) { 0x7F })
        }.toByteArray()
        val apk = buildSyntheticApkWithRawPairs(
            entries = mapOf("AndroidManifest.xml" to "manifest".toByteArray()),
            pairsBytes = pairsOut,
        )

        val schemes = ApkSignatureInspector.detectSchemes(apk)

        assertFalse(schemes.hasV2, "Signing block with unparsed trailing bytes must be rejected")
    }

    private fun buildSyntheticApk(entries: Map<String, ByteArray>, blockIds: List<Int>): File {
        val pairsOut = ByteArrayOutputStream()
        for (id in blockIds) {
            val payload = ByteArray(4) { 0x2A }
            val pairLen = 4L + payload.size
            val hdr = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                .putLong(pairLen)
                .putInt(id)
                .array()
            pairsOut.write(hdr)
            pairsOut.write(payload)
        }
        return buildSyntheticApkWithRawPairs(entries, pairsOut.toByteArray())
    }

    private fun buildSyntheticApkWithRawPairs(entries: Map<String, ByteArray>, pairsBytes: ByteArray): File {
        val rawZip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                entries.forEach { (name, data) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(data)
                    zos.closeEntry()
                }
            }
        }.toByteArray()

        // Locate EoCD and Central Directory offset in the standard ZIP
        val eocdPos = findEocd(rawZip)
        val eocd = ByteBuffer.wrap(rawZip, eocdPos, 22).slice().order(ByteOrder.LITTLE_ENDIAN)
        val cdOffset = eocd.getInt(16)

        // Build APK Signing Block per AOSP spec:
        // [uint64 size][pairs...][uint64 size][16-byte "APK Sig Block 42"]
        val blockSizeField = pairsBytes.size.toLong() + 8L + 16L
        val sigBlock = ByteArrayOutputStream().apply {
            write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(blockSizeField).array())
            write(pairsBytes)
            write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(blockSizeField).array())
            write("APK Sig Block 42".toByteArray(Charsets.US_ASCII))
        }.toByteArray()

        // Splice APK Signing Block right before Central Directory and shift EoCD cdOffset
        val patched = ByteArrayOutputStream().apply {
            write(rawZip, 0, cdOffset)
            write(sigBlock)
            val tail = rawZip.copyOfRange(cdOffset, rawZip.size)
            val tailEocdPos = eocdPos - cdOffset
            ByteBuffer.wrap(tail, tailEocdPos + 16, 4).slice().order(ByteOrder.LITTLE_ENDIAN)
                .putInt(cdOffset + sigBlock.size)
            write(tail)
        }.toByteArray()

        val outFile = tempDir.resolve("synthetic.apk").toFile()
        outFile.writeBytes(patched)
        return outFile
    }

    private fun findEocd(bytes: ByteArray): Int {
        for (i in bytes.size - 22 downTo 0) {
            if (bytes[i] == 0x50.toByte() &&
                bytes[i + 1] == 0x4b.toByte() &&
                bytes[i + 2] == 0x05.toByte() &&
                bytes[i + 3] == 0x06.toByte()
            ) {
                return i
            }
        }
        error("EoCD not found")
    }
}
