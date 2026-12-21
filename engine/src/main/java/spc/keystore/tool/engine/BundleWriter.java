// SPDX-FileCopyrightText: 2026 Shashank Vishwanath Poojari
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
        ZipOutputStream zip = new ZipOutputStream(out);
        put(zip, "release.p12", r.p12);
        put(zip, "ANDROID_KEYSTORE_BASE64.txt", r.base64.getBytes(StandardCharsets.US_ASCII));
        put(zip, "certificate_info.txt", r.certificateInfo.getBytes(StandardCharsets.UTF_8));
        put(zip, "upload_certificate.pem", r.certificatePem.getBytes(StandardCharsets.US_ASCII));
        if (includePassword) {
            byte[] pw = r.passwordUtf8();
            try {
                put(zip, "KEYSTORE_PASSWORD.txt", pw);
            } finally {
                java.util.Arrays.fill(pw, (byte) 0);
            }
        }
        zip.finish();
        zip.flush();
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }
}
