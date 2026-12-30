// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool.engine;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeystoreInspectorTest {

    @Test
    void inspectsOurOwnKeystore() throws Exception {
        KeystoreEngine.Request r = KeystoreEngineTest.req();
        r.orgUnit = "Apps";
        KeystoreEngine.Result res = KeystoreEngine.generate(r);
        List<KeystoreInspector.Entry> es = KeystoreInspector.inspect(res.p12, res.passwordCopy());
        assertEquals(1, es.size());
        KeystoreInspector.Entry e = es.get(0);
        assertTrue(e.isKeyEntry);
        assertTrue(e.keyUnlocksWithStorePassword);
        assertEquals(res.sha256, e.sha256);
        assertEquals(res.sha1, e.sha1);
        assertEquals("CN=Test App,OU=Apps,O=Studio,C=IN", e.subject);
        assertEquals("RSA 2048-bit", e.keyDescription);
        assertTrue("SHA384withRSA".equalsIgnoreCase(e.sigAlgorithm), "unexpected sigAlgorithm: " + e.sigAlgorithm);
        assertTrue(e.usesModernMac, "Keystore Tool keystores must use modern SHA-256 MAC");
        assertEquals("SHA-256", e.macAlgorithm);
        assertEquals(res.certificatePem, e.certificatePem);
    }

    @Test
    void wrongPasswordAndGarbageBothThrowIOException() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(KeystoreEngineTest.req());
        assertThrows(IOException.class, () -> KeystoreInspector.inspect(res.p12, "nope-nope".toCharArray()));
        assertThrows(IOException.class, () -> KeystoreInspector.inspect(new byte[]{1, 2, 3, 4}, "whatever".toCharArray()));
        assertThrows(IOException.class, () -> KeystoreInspector.inspect(null, "whatever".toCharArray()));
        assertThrows(IOException.class, () -> KeystoreInspector.inspect(new byte[0], "whatever".toCharArray()));
    }

    /** The important one: keystores made by the real keytool on each JDK (JDK 17+ defaults to AES/HmacSHA256). */
    @ParameterizedTest
    @ValueSource(strings = {"8", "11", "17", "21"})
    void inspectsKeystoresMadeByRealKeytool(String jdk, @TempDir File dir) throws Exception {
        File keytool = new File("/usr/lib/jvm/java-" + jdk + "-openjdk-amd64/bin/keytool");
        assumeTrue(keytool.canExecute(), "JDK " + jdk + " not installed");
        File p12 = new File(dir, "k.p12");
        run(keytool.getPath(), "-genkeypair", "-storetype", "PKCS12", "-keystore", p12.getPath(),
                "-alias", "FromKeytool", "-keyalg", "RSA", "-keysize", "2048", "-validity", "365",
                "-storepass", "changeit", "-keypass", "changeit", "-dname", "CN=Kt User, O=Kt Org, C=US");
        String listing = run(keytool.getPath(), "-list", "-v", "-keystore", p12.getPath(), "-storepass", "changeit");
        String wantSha256 = null;
        for (String line : listing.split("\n")) if (line.contains("SHA256:")) wantSha256 = line.split("SHA256:")[1].trim();
        assertNotNull(wantSha256);

        List<KeystoreInspector.Entry> es = KeystoreInspector.inspect(Files.readAllBytes(p12.toPath()), "changeit".toCharArray());
        assertEquals(1, es.size());
        assertEquals(wantSha256, es.get(0).sha256, "JDK " + jdk + " keystore");
        assertEquals("fromkeytool", es.get(0).alias.toLowerCase());
        assertTrue(es.get(0).keyUnlocksWithStorePassword);
        assertEquals("CN=Kt User,O=Kt Org,C=US", es.get(0).subject);
    }

    private static String run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        byte[] out = p.getInputStream().readAllBytes();
        assertTrue(p.waitFor(60, TimeUnit.SECONDS));
        assertEquals(0, p.exitValue(), new String(out));
        return new String(out);
    }
}
