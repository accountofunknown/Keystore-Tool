// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool.engine;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Zip export. The password file is OFF by default so a leaked zip does not carry both halves of the secret. */
public final class BundleWriter {
    private BundleWriter() {}

    public static void writeZip(KeystoreEngine.Result r, boolean includePassword, OutputStream out) throws IOException {
        String safeAlias = sanitizeAlias(r.alias);
        String p12Name = safeAlias.isEmpty() ? "release.p12" : safeAlias + ".p12";
        String pemName = safeAlias.isEmpty() ? "upload_certificate.pem" : safeAlias + "-upload-cert.pem";
        String pwName = safeAlias.isEmpty() ? "KEYSTORE_PASSWORD.txt" : safeAlias + "-password.txt";

        ZipOutputStream zip = new ZipOutputStream(out);
        put(zip, p12Name, r.p12);
        put(zip, "ANDROID_KEYSTORE_BASE64.txt", r.base64().getBytes(StandardCharsets.US_ASCII));
        put(zip, "certificate_info.txt", r.certificateInfo.getBytes(StandardCharsets.UTF_8));
        put(zip, pemName, r.certificatePem.getBytes(StandardCharsets.US_ASCII));
        if (includePassword) {
            byte[] pw = r.passwordUtf8();
            try {
                put(zip, pwName, pw);
            } finally {
                java.util.Arrays.fill(pw, (byte) 0);
            }
        }
        zip.finish();
        zip.flush();
    }

    /** Produces a filesystem-safe filename prefix from the key alias. */
    public static String sanitizeAlias(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().replaceAll("[^A-Za-z0-9._-]+", "_");
        int start = 0;
        int end = cleaned.length();
        while (start < end && isTrimChar(cleaned.charAt(start))) start++;
        while (end > start && isTrimChar(cleaned.charAt(end - 1))) end--;
        return cleaned.substring(start, end);
    }

    private static boolean isTrimChar(char c) {
        return c == '.' || c == '_' || c == '-';
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }
}
