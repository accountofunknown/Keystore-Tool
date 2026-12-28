// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.PublicKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.DSAPublicKey
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile
import javax.security.auth.x500.X500Principal
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x500.style.IETFUtils
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.util.encoders.Base64

data class ApkSignSchemes(
    val hasV1: Boolean = false,
    val hasV2: Boolean = false,
    val hasV3: Boolean = false,
    val hasV31: Boolean = false,
) {
    fun primaryBadgeLabel(): String {
        val parts = buildList {
            if (hasV1 && !hasV2 && !hasV3 && !hasV31) add("v1 (JAR)")
            else if (hasV1) add("v1")
            if (hasV2) add("v2")
            if (hasV3) add("v3")
            if (hasV31) add("v3.1")
        }
        return if (parts.isEmpty()) "Scheme unknown" else "Scheme ${parts.joinToString(" + ")}"
    }
}

data class ApkSignerCert(
    val index: Int,
    val commonName: String,
    val roleSubtitle: String,
    val schemeBadge: String,
    val isRotated: Boolean,
    val subject: String,
    val issuer: String,
    val serialHex: String,
    val sigAlgorithm: String,
    val keyDescription: String,
    val notBefore: Date,
    val notAfter: Date,
    val sha1: String,
    val sha256: String,
    val certificatePem: String,
)

data class ApkInspectionResult(
    val displayTitle: String,
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long?,
    val targetSdk: Int?,
    val schemes: ApkSignSchemes,
    val hasKeyRotation: Boolean,
    val signers: List<ApkSignerCert>,
    val fileSizeBytes: Long? = null,
)

data class InstalledAppSummary(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val targetSdk: Int,
    val isSystemApp: Boolean,
)

object ApkSignatureInspector {

    private const val MAX_APK_BYTES = 512L * 1024L * 1024L // 512 MB streaming cap
    private const val MAX_SIGNATURE_ENTRY_BYTES = 2 * 1024 * 1024 // 2 MB cap per META-INF signature block
    private const val TEMP_FILE_PREFIX = "inspect-"
    private const val TEMP_FILE_SUFFIX = ".apk"
    private const val ZIP_EOCD_SIG = 0x06054b50
    private val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)
    private const val APK_SIG_SCHEME_V2_BLOCK_ID = 0x7109871a
    private const val APK_SIG_SCHEME_V3_BLOCK_ID = 0xf05368c0.toInt()
    private const val APK_SIG_SCHEME_V31_BLOCK_ID = 0x1b93ad61
    private val HEX = "0123456789ABCDEF".toCharArray()

    private const val MAX_ICON_CACHE_ENTRIES = 80

    // Bounded in-memory LRU cache for lazily decoded app icons (JVM-safe for unit tests, avoids OOM).
    private val iconCacheLock = Any()
    private val iconCache = object : LinkedHashMap<String, ImageBitmap>(MAX_ICON_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_ICON_CACHE_ENTRIES
    }

    fun getCachedAppIcon(packageName: String): ImageBitmap? = synchronized(iconCacheLock) {
        iconCache[packageName]
    }

    fun loadAppIcon(ctx: Context, packageName: String, sizePx: Int): ImageBitmap? {
        getCachedAppIcon(packageName)?.let { return it }
        return runCatching {
            val drawable = ctx.packageManager.getApplicationIcon(packageName)
            val bmp = drawableToImageBitmap(drawable, sizePx.coerceAtLeast(48))
            synchronized(iconCacheLock) {
                iconCache[packageName] = bmp
            }
            bmp
        }.getOrNull()
    }

    fun clearIconCache() {
        synchronized(iconCacheLock) {
            iconCache.clear()
        }
    }

    fun inspectApkFile(
        ctx: Context,
        uri: Uri,
        displayName: String,
    ): ApkInspectionResult {
        cleanupStaleCacheFiles(ctx.cacheDir)
        val tmpFile = File(ctx.cacheDir, "$TEMP_FILE_PREFIX${UUID.randomUUID()}$TEMP_FILE_SUFFIX")
        try {
            var streamedBytes = 0L
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                tmpFile.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        streamedBytes += n
                        if (streamedBytes > MAX_APK_BYTES) {
                            throw IOException("APK file exceeds the 512 MB inspection limit.")
                        }
                        output.write(buf, 0, n)
                    }
                    if (streamedBytes < 22L) {
                        throw IOException("Selected file is too small to be a valid APK archive.")
                    }
                }
            } ?: throw IOException("Cannot open the selected APK file.")

            val schemes = detectSchemes(tmpFile)
            val pm = ctx.packageManager
            val pkgInfo = getArchivePackageInfo(pm, tmpFile.absolutePath)

            val rawCerts = extractCertsFromPackageInfo(pkgInfo)
            val (certs, hasRotation) = if (rawCerts.first.isNotEmpty()) {
                rawCerts
            } else {
                val fallback = extractCertsFallback(tmpFile)
                fallback to false
            }

            if (certs.isEmpty()) {
                throw IOException(
                    "No valid v1, v2, or v3 signing blocks were found in this archive, or the APK manifest digest is corrupted.",
                )
            }

            val signers = buildSignerList(certs, schemes, hasRotation)
            val versionCode = pkgInfo?.let { getVersionCodeCompat(it) }
            val targetSdk = pkgInfo?.applicationInfo?.targetSdkVersion?.takeIf { it > 0 }

            return ApkInspectionResult(
                displayTitle = displayName,
                packageName = pkgInfo?.packageName,
                versionName = pkgInfo?.versionName,
                versionCode = versionCode,
                targetSdk = targetSdk,
                schemes = schemes,
                hasKeyRotation = hasRotation,
                signers = signers,
                fileSizeBytes = streamedBytes,
            )
        } finally {
            tmpFile.delete()
        }
    }

    fun listInstalledApps(ctx: Context): List<InstalledAppSummary> {
        val pm = ctx.packageManager
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }

        return packages.mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val label = runCatching { pm.getApplicationLabel(ai).toString() }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: pi.packageName
            InstalledAppSummary(
                packageName = pi.packageName,
                appName = label,
                versionName = pi.versionName,
                targetSdk = ai.targetSdkVersion,
                isSystemApp = isSystem,
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.appName })
    }

    fun inspectInstalledApp(ctx: Context, packageName: String): ApkInspectionResult {
        val pm = ctx.packageManager
        val pkgInfo = getInstalledPackageInfo(pm, packageName)
            ?: throw IOException("Package $packageName could not be inspected.")
        val ai = pkgInfo.applicationInfo
        val label = ai?.let {
            runCatching { pm.getApplicationLabel(it).toString() }.getOrNull()?.takeIf { s -> s.isNotBlank() }
        } ?: packageName

        val apkPath = ai?.publicSourceDir ?: ai?.sourceDir
        val schemes = if (!apkPath.isNullOrBlank()) {
            val f = File(apkPath)
            if (f.isFile && f.canRead()) runCatching { detectSchemes(f) }.getOrDefault(ApkSignSchemes()) else ApkSignSchemes()
        } else {
            ApkSignSchemes()
        }

        val (certs, hasRotation) = extractCertsFromPackageInfo(pkgInfo)
        if (certs.isEmpty()) {
            throw IOException("No signing certificates were returned by PackageManager for $packageName.")
        }

        return ApkInspectionResult(
            displayTitle = label,
            packageName = pkgInfo.packageName,
            versionName = pkgInfo.versionName,
            versionCode = getVersionCodeCompat(pkgInfo),
            targetSdk = ai?.targetSdkVersion?.takeIf { it > 0 },
            schemes = schemes,
            hasKeyRotation = hasRotation,
            signers = buildSignerList(certs, schemes, hasRotation),
        )
    }

    // ------------------------------------------------------------------ PackageManager compat

    private fun getArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
        }
    }.getOrNull()

    private fun getInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        }
    }.getOrNull()

    private fun getVersionCodeCompat(pi: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pi.versionCode.toLong()
        }

    private fun extractCertsFromPackageInfo(pi: PackageInfo?): Pair<List<X509Certificate>, Boolean> {
        if (pi == null) return emptyList<X509Certificate>() to false
        val cf = CertificateFactory.getInstance("X.509")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = pi.signingInfo ?: return emptyList<X509Certificate>() to false
            if (si.hasPastSigningCertificates()) {
                val history = si.signingCertificateHistory
                    ?.mapNotNull { sig ->
                        runCatching {
                            cf.generateCertificate(ByteArrayInputStream(sig.toByteArray())) as? X509Certificate
                        }.getOrNull()
                    }
                    .orEmpty()
                if (history.size > 1) {
                    // Android returns signingCertificateHistory oldest -> newest; display newest (Current Key) first.
                    return history.reversed() to true
                }
            }
            val current = si.apkContentsSigners
                ?.mapNotNull { sig ->
                    runCatching {
                        cf.generateCertificate(ByteArrayInputStream(sig.toByteArray())) as? X509Certificate
                    }.getOrNull()
                }
                .orEmpty()
            return current to false
        } else {
            @Suppress("DEPRECATION")
            val sigs = pi.signatures ?: return emptyList<X509Certificate>() to false
            val certs = sigs.mapNotNull { sig ->
                runCatching {
                    cf.generateCertificate(ByteArrayInputStream(sig.toByteArray())) as? X509Certificate
                }.getOrNull()
            }
            return certs to false
        }
    }

    // ------------------------------------------------------------------ APK Signing Block (v2/v3/v3.1) & JAR (v1)

    internal fun detectSchemes(apkFile: File): ApkSignSchemes {
        var hasV1 = false
        var hasV2 = false
        var hasV3 = false
        var hasV31 = false

        runCatching {
            ZipFile(apkFile).use { zf ->
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name.uppercase(Locale.US)
                    if (name.startsWith("META-INF/") &&
                        !name.substring(9).contains('/') &&
                        (name.endsWith(".RSA") || name.endsWith(".DSA") || name.endsWith(".EC"))
                    ) {
                        hasV1 = true
                        break
                    }
                }
            }
        }

        runCatching {
            readApkSigningBlockIds(apkFile).forEach { id ->
                when (id) {
                    APK_SIG_SCHEME_V2_BLOCK_ID -> hasV2 = true
                    APK_SIG_SCHEME_V3_BLOCK_ID -> hasV3 = true
                    APK_SIG_SCHEME_V31_BLOCK_ID -> hasV31 = true
                }
            }
        }

        return ApkSignSchemes(hasV1 = hasV1, hasV2 = hasV2, hasV3 = hasV3, hasV31 = hasV31)
    }

    private fun readApkSigningBlockIds(apkFile: File): Set<Int> {
        val ids = mutableSetOf<Int>()
        RandomAccessFile(apkFile, "r").use { raf ->
            val fileLen = raf.length()
            if (fileLen < 22) return emptySet()

            // Search backwards for ZIP End of Central Directory (max comment = 65535 bytes)
            val searchLen = minOf(fileLen, 65557L).toInt()
            val tail = ByteArray(searchLen)
            raf.seek(fileLen - searchLen)
            raf.readFully(tail)

            var eocdPos = -1
            for (i in searchLen - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4b.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    val commentLen = ((tail[i + 20].toInt() and 0xFF) or ((tail[i + 21].toInt() and 0xFF) shl 8))
                    if (i + 22 + commentLen == searchLen) {
                        eocdPos = i
                        break
                    }
                }
            }
            if (eocdPos < 0) return emptySet()

            val eocdBuf = ByteBuffer.wrap(tail, eocdPos, 22).slice().order(ByteOrder.LITTLE_ENDIAN)
            if (eocdBuf.getInt(0) != ZIP_EOCD_SIG) return emptySet()
            val centralDirOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL
            if (centralDirOffset < 32 || centralDirOffset > fileLen) return emptySet()

            // Check 24-byte footer right before Central Directory: [uint64 size][16-byte magic]
            val footer = ByteArray(24)
            raf.seek(centralDirOffset - 24)
            raf.readFully(footer)
            for (i in 0 until 16) {
                if (footer[8 + i] != APK_SIG_BLOCK_MAGIC[i]) return emptySet()
            }
            val blockSizeFooter = ByteBuffer.wrap(footer, 0, 8).order(ByteOrder.LITTLE_ENDIAN).long
            if (blockSizeFooter < 24 || blockSizeFooter > centralDirOffset - 8) return emptySet()

            val blockStart = centralDirOffset - blockSizeFooter - 8
            raf.seek(blockStart)
            val headerBytes = ByteArray(8)
            raf.readFully(headerBytes)
            val blockSizeHeader = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN).long
            if (blockSizeHeader != blockSizeFooter) return emptySet()

            // Parse ID-value pairs: [uint64 len][uint32 id][len-4 bytes value]
            val pairsEnd = centralDirOffset - 24
            var pos = blockStart + 8
            val pairHeader = ByteArray(12)
            while (pos + 12 <= pairsEnd) {
                raf.seek(pos)
                raf.readFully(pairHeader)
                val bb = ByteBuffer.wrap(pairHeader).order(ByteOrder.LITTLE_ENDIAN)
                val pairLen = bb.long
                val id = bb.int
                if (pairLen < 4 || pairLen > pairsEnd - pos - 8) break
                ids.add(id)
                pos += 8 + pairLen
            }
        }
        return ids
    }

    /** Bounded fallback for v1-signed APKs if PackageManager cannot parse the archive manifest. */
    private fun extractCertsFallback(apkFile: File): List<X509Certificate> = runCatching {
        val cf = CertificateFactory.getInstance("X.509")
        val found = mutableListOf<X509Certificate>()
        ZipFile(apkFile).use { zf ->
            val entries = zf.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                val upper = e.name.uppercase(Locale.US)
                if (upper.startsWith("META-INF/") &&
                    !upper.substring(9).contains('/') &&
                    (upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC"))
                ) {
                    val bytes = zf.getInputStream(e).use { readEntryBounded(it, MAX_SIGNATURE_ENTRY_BYTES) }
                        ?: continue
                    runCatching {
                        val cms = CMSSignedData(bytes)
                        @Suppress("UNCHECKED_CAST")
                        val matches = cms.certificates.getMatches(null)
                        for (holder in matches) {
                            val cert = cf.generateCertificate(ByteArrayInputStream(holder.encoded)) as? X509Certificate
                            if (cert != null) found.add(cert)
                        }
                    }
                }
            }
        }
        found.distinctBy { fingerprint("SHA-256", it) }
    }.getOrDefault(emptyList())

    private fun readEntryBounded(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun cleanupStaleCacheFiles(cacheDir: File) {
        runCatching {
            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    file.name.startsWith(TEMP_FILE_PREFIX) &&
                    file.name.endsWith(TEMP_FILE_SUFFIX)
                ) {
                    file.delete()
                }
            }
        }
    }

    // ------------------------------------------------------------------ Formatting & Builders

    private fun buildSignerList(
        certs: List<X509Certificate>,
        schemes: ApkSignSchemes,
        hasRotation: Boolean,
    ): List<ApkSignerCert> = certs.mapIndexed { idx, cert ->
        val isRotated = hasRotation && idx > 0
        val cn = extractDisplayName(cert)
        val role = when {
            hasRotation && idx == 0 -> "Active signing certificate"
            isRotated -> "Rotated ancestor in v3 lineage"
            else -> "Public signing certificate"
        }
        val schemeBadge = when {
            isRotated && schemes.hasV2 && idx == certs.lastIndex -> "Rotated · v2 Fallback"
            isRotated -> "Rotated Ancestor"
            hasRotation && schemes.hasV31 -> "Scheme v3.1"
            hasRotation && schemes.hasV3 -> "Scheme v3"
            else -> schemes.primaryBadgeLabel()
        }
        ApkSignerCert(
            index = idx + 1,
            commonName = cn,
            roleSubtitle = role,
            schemeBadge = schemeBadge,
            isRotated = isRotated,
            subject = cert.subjectX500Principal.getName(X500Principal.RFC2253),
            issuer = cert.issuerX500Principal.getName(X500Principal.RFC2253),
            serialHex = cert.serialNumber.toString(16).uppercase(Locale.US),
            sigAlgorithm = cert.sigAlgName,
            keyDescription = describePublicKey(cert.publicKey),
            notBefore = cert.notBefore,
            notAfter = cert.notAfter,
            sha1 = fingerprint("SHA-1", cert),
            sha256 = fingerprint("SHA-256", cert),
            certificatePem = toPem(cert),
        )
    }

    private fun extractDisplayName(cert: X509Certificate): String = runCatching {
        val x500 = X500Name(cert.subjectX500Principal.name)
        val cnRdn = x500.getRDNs(BCStyle.CN).firstOrNull()?.first?.value
        if (cnRdn != null) return IETFUtils.valueToString(cnRdn)
        val oRdn = x500.getRDNs(BCStyle.O).firstOrNull()?.first?.value
        if (oRdn != null) return IETFUtils.valueToString(oRdn)
        "Certificate"
    }.getOrDefault("Certificate")

    private fun describePublicKey(pk: PublicKey): String = when (pk) {
        is RSAPublicKey -> "RSA ${pk.modulus.bitLength()}-bit"
        is ECPublicKey -> {
            val bits = pk.params.order.bitLength()
            when (bits) {
                256 -> "ECDSA P-256"
                384 -> "ECDSA P-384"
                521 -> "ECDSA P-521"
                else -> "ECDSA $bits-bit"
            }
        }
        is DSAPublicKey -> "DSA ${pk.params.p.bitLength()}-bit"
        else -> pk.algorithm
    }

    private fun fingerprint(algorithm: String, cert: X509Certificate): String {
        val d = MessageDigest.getInstance(algorithm).digest(cert.encoded)
        val sb = StringBuilder(d.size * 3)
        for (i in d.indices) {
            if (i > 0) sb.append(':')
            val b = d[i].toInt() and 0xFF
            sb.append(HEX[b ushr 4]).append(HEX[b and 0x0F])
        }
        return sb.toString()
    }

    private fun toPem(cert: X509Certificate): String {
        val b64 = Base64.toBase64String(cert.encoded)
        val sb = StringBuilder(b64.length + 80)
        sb.append("-----BEGIN CERTIFICATE-----\n")
        var i = 0
        while (i < b64.length) {
            sb.append(b64, i, minOf(i + 64, b64.length)).append('\n')
            i += 64
        }
        sb.append("-----END CERTIFICATE-----\n")
        return sb.toString()
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp.asImageBitmap()
    }
}
