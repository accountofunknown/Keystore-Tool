// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool.tools;

import spc.keystore.tool.engine.BundleWriter;
import spc.keystore.tool.engine.KeystoreEngine;
import spc.keystore.tool.engine.ValidationException;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Desktop/CI harness. Reads keystore parameters from environment variables and writes
 * release.p12, ANDROID_KEYSTORE_BASE64.txt, KEYSTORE_PASSWORD.txt, certificate_info.txt,
 * upload_certificate.pem, and bundle.zip to args[0].
 */
public final class Cli {
    public static void main(String[] args) throws Exception {
        File dir = new File(args.length > 0 ? args[0] : "out");
        dir.mkdirs();
        KeystoreEngine.Request r = new KeystoreEngine.Request();
        r.alias = env("KEY_ALIAS");
        r.password = env("INPUT_PASSWORD").toCharArray();
        r.commonName = env("COMMON_NAME");
        r.organization = env("ORGANIZATION");
        r.country = env("COUNTRY");
        r.orgUnit = env("ORG_UNIT");
        r.locality = env("LOCALITY");
        r.state = env("STATE");
        String v = env("VALIDITY_DAYS");
        String k = env("KEY_SIZE");
        if (!v.isEmpty()) r.validityDays = Integer.parseInt(v);
        if (!k.isEmpty()) r.keySize = Integer.parseInt(k);

        KeystoreEngine.Result res = null;
        try {
            res = KeystoreEngine.generate(r);
            Files.write(new File(dir, "release.p12").toPath(), res.p12);
            Files.write(new File(dir, "ANDROID_KEYSTORE_BASE64.txt").toPath(), res.base64().getBytes(StandardCharsets.US_ASCII));
            byte[] pwb = res.passwordUtf8();
            try {
                Files.write(new File(dir, "KEYSTORE_PASSWORD.txt").toPath(), pwb);
            } finally {
                java.util.Arrays.fill(pwb, (byte) 0);
            }
            Files.write(new File(dir, "certificate_info.txt").toPath(), res.certificateInfo.getBytes(StandardCharsets.UTF_8));
            Files.write(new File(dir, "upload_certificate.pem").toPath(), res.certificatePem.getBytes(StandardCharsets.US_ASCII));
            try (FileOutputStream z = new FileOutputStream(new File(dir, "bundle.zip"))) {
                BundleWriter.writeZip(res, false, z);
            }
            System.out.println("OK alias=" + res.alias + " sha256=" + res.sha256);
        } catch (ValidationException e) {
            System.err.println("INVALID " + e.field + ": " + e.getMessage());
            System.exit(1);
        } finally {
            if (r.password != null) java.util.Arrays.fill(r.password, '\0');
            if (res != null) res.wipe();
        }
    }

    private static String env(String n) {
        String v = System.getenv(n);
        return v == null ? "" : v;
    }
}
