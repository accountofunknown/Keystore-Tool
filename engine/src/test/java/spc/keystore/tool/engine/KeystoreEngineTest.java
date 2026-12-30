// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool.engine;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.asn1.ASN1String;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.pkcs.PKCS12PfxPdu;
import org.junit.jupiter.api.Test;

class KeystoreEngineTest {

    static KeystoreEngine.Request req() {
        KeystoreEngine.Request r = new KeystoreEngine.Request();
        r.alias = "Release";
        r.commonName = "Test App";
        r.organization = "Studio";
        r.country = "in";
        r.keySize = 2048; // keeps the suite fast; 4096 is covered once below
        return r;
    }

    /** Opens the p12 with the JDK's own PKCS12 provider: proves it is readable by a different implementation. */
    static KeyStore openWithJdk(byte[] p12, char[] pw) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(new ByteArrayInputStream(p12), pw);
        return ks;
    }

    @Test
    void autoGeneratesRandom32HexPassword() throws Exception {
        KeystoreEngine.Result a = KeystoreEngine.generate(req());
        KeystoreEngine.Result b = KeystoreEngine.generate(req());
        assertTrue(a.passwordWasGenerated);
        assertTrue(new String(a.passwordCopy()).matches("[0-9a-f]{32}"));
        assertNotEquals(new String(a.passwordCopy()), new String(b.passwordCopy()));
        assertNotEquals(a.sha256, b.sha256, "each run must produce a different key");
    }

    @Test
    void typedPasswordIsUsedAndOpensTheKeystore() throws Exception {
        KeystoreEngine.Request r = req();
        r.password = "My P@ss#123 !".toCharArray(); // spaces and symbols on purpose
        KeystoreEngine.Result res = KeystoreEngine.generate(r);
        assertFalse(res.passwordWasGenerated);
        KeyStore ks = openWithJdk(res.p12, "My P@ss#123 !".toCharArray());
        assertTrue(ks.isKeyEntry("release"));
        assertNotNull(ks.getKey("release", "My P@ss#123 !".toCharArray()));
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        assertThrows(IOException.class, () -> openWithJdk(res.p12, "wrong-password".toCharArray()));
    }

    @Test
    void usesModernPbes2Sha256Mac() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        PKCS12PfxPdu pdu = new PKCS12PfxPdu(res.p12);
        assertEquals(NISTObjectIdentifiers.id_sha256, pdu.getMacAlgorithmID().getAlgorithm(),
                "PKCS12 MAC must use SHA-256");
        assertTrue(res.certificateInfo.contains("AES-256-CBC"));
        assertTrue(res.certificateInfo.contains("HmacSHA256"));
    }

    @Test
    void certificatePemIsValidX509() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        assertTrue(res.certificatePem.startsWith("-----BEGIN CERTIFICATE-----\n"));
        assertTrue(res.certificatePem.endsWith("-----END CERTIFICATE-----\n"));
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        X509Certificate parsed = (X509Certificate) cf.generateCertificate(
                new ByteArrayInputStream(res.certificatePem.getBytes(StandardCharsets.US_ASCII)));
        assertEquals(res.sha256, KeystoreEngine.fingerprint("SHA-256", parsed));
    }

    @Test
    void certificateFieldsAreCorrect() throws Exception {
        KeystoreEngine.Request r = req();
        r.orgUnit = "Apps";
        r.locality = "Mumbai";
        r.state = "Maharashtra";
        r.validityDays = 9000;
        KeystoreEngine.Result res = KeystoreEngine.generate(r);
        KeyStore ks = openWithJdk(res.p12, res.passwordCopy());
        X509Certificate c = (X509Certificate) ks.getCertificate("release");

        assertEquals("CN=Test App,OU=Apps,O=Studio,L=Mumbai,ST=Maharashtra,C=IN",
                c.getSubjectX500Principal().getName(X500Principal.RFC2253));
        assertEquals(c.getSubjectX500Principal(), c.getIssuerX500Principal(), "self-signed");
        assertEquals("SHA384withRSA", c.getSigAlgName());
        assertEquals(3, c.getVersion());
        assertEquals(2048, ((RSAPublicKey) c.getPublicKey()).getModulus().bitLength());
        long days = (c.getNotAfter().getTime() - c.getNotBefore().getTime()) / 86_400_000L;
        assertEquals(9000, days);
        assertTrue(c.getNotBefore().getTime() <= System.currentTimeMillis());
        assertNotNull(c.getExtensionValue("2.5.29.14"), "SubjectKeyIdentifier present");
        c.verify(c.getPublicKey());
    }

    @Test
    void optionalDnFieldsAreOmittedWhenBlank() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        X509Certificate c = (X509Certificate) openWithJdk(res.p12, res.passwordCopy()).getCertificate("release");
        assertEquals("CN=Test App,O=Studio,C=IN", c.getSubjectX500Principal().getName(X500Principal.RFC2253));
    }

    @Test
    void privateKeyMatchesCertificate() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        KeyStore ks = openWithJdk(res.p12, res.passwordCopy());
        PrivateKey k = (PrivateKey) ks.getKey("release", res.passwordCopy());
        X509Certificate c = (X509Certificate) ks.getCertificate("release");
        byte[] msg = "challenge".getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(k);
        s.update(msg);
        byte[] sig = s.sign();
        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(c.getPublicKey());
        v.update(msg);
        assertTrue(v.verify(sig));
    }

    @Test
    void specialCharactersAndUnicodeSurviveInTheName() throws Exception {
        KeystoreEngine.Request r = req();
        r.commonName = "Smith, John + Co \"Q\" <x>;#";
        r.organization = "A=B \\ शंकर Ünï";
        KeystoreEngine.Result res = KeystoreEngine.generate(r);
        X509Certificate c = (X509Certificate) openWithJdk(res.p12, res.passwordCopy()).getCertificate("release");
        X500Name x500 = X500Name.getInstance(c.getSubjectX500Principal().getEncoded());
        String gotCn = ((ASN1String) x500.getRDNs(BCStyle.CN)[0].getFirst().getValue()).getString();
        String gotO = ((ASN1String) x500.getRDNs(BCStyle.O)[0].getFirst().getValue()).getString();
        assertEquals(r.commonName, gotCn);
        assertEquals(r.organization, gotO);
    }

    @Test
    void countryIsUppercased() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        assertTrue(res.certificateInfo.contains("C=IN"));
    }

    @Test
    void fingerprintsMatchIndependentComputation() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        X509Certificate c = (X509Certificate) openWithJdk(res.p12, res.passwordCopy()).getCertificate("release");
        assertEquals(colon(MessageDigest.getInstance("SHA-256").digest(c.getEncoded())), res.sha256);
        assertEquals(colon(MessageDigest.getInstance("SHA-1").digest(c.getEncoded())), res.sha1);
        assertTrue(res.certificateInfo.contains(res.sha256));
    }

    @Test
    void base64MatchesP12() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        String b64 = res.base64();
        assertArrayEquals(res.p12, java.util.Base64.getDecoder().decode(b64));
        assertFalse(b64.contains("\n"), "single line, ready to paste into a CI secret");
    }

    @Test
    void zipExcludesPasswordByDefaultAndIncludesItOnRequest() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        Map<String, byte[]> plain = unzip(res, false);
        Map<String, byte[]> full = unzip(res, true);
        assertEquals(List.of("ANDROID_KEYSTORE_BASE64.txt", "Release-upload-cert.pem", "Release.p12", "certificate_info.txt"),
                sorted(plain));
        assertEquals(5, full.size());
        assertEquals(res.certificatePem, new String(plain.get("Release-upload-cert.pem"), StandardCharsets.US_ASCII));
        assertArrayEquals(res.passwordUtf8(), full.get("Release-password.txt"));
        assertArrayEquals(res.p12, plain.get("Release.p12"));
    }

    @Test
    void wipeZeroesPasswordAndP12() throws Exception {
        KeystoreEngine.Result res = KeystoreEngine.generate(req());
        res.wipe();
        for (char ch : res.passwordCopy()) assertEquals('\0', ch);
        for (byte b : res.p12) assertEquals(0, b);
    }

    @Test
    void validationRejectsBadInput() {
        List<Consumer<KeystoreEngine.Request>> badCases = List.of(
                r -> r.alias = "  ",
                r -> r.alias = "key-\uD83D\uDD11", // emoji (non-BMP surrogate pair)
                r -> r.commonName = "",
                r -> r.commonName = "x".repeat(65),
                r -> r.organization = "",
                r -> r.organization = "line\nbreak",
                r -> r.country = "",
                r -> r.country = "IND",
                r -> r.country = "1N",
                r -> r.password = "abc".toCharArray(),
                r -> r.password = "1234567".toCharArray(), // 7 chars (< 8 min)
                r -> r.password = "pässwörd1".toCharArray(),
                r -> r.validityDays = 0,
                r -> r.validityDays = 36501,
                r -> r.keySize = 1024
        );
        for (Consumer<KeystoreEngine.Request> mutate : badCases) {
            KeystoreEngine.Request r = req();
            mutate.accept(r);
            assertThrows(ValidationException.class, () -> KeystoreEngine.validate(r));
        }
    }

    @Test
    void validationReportsTheFieldName() {
        KeystoreEngine.Request r = req();
        r.country = "IND";
        ValidationException e = assertThrows(ValidationException.class, () -> KeystoreEngine.validate(r));
        assertEquals("country", e.field);
    }

    @Test
    void validationAcceptsCommasAndBlankOptionals() throws Exception {
        KeystoreEngine.Request r = req();
        r.commonName = "Smith, John";
        r.password = new char[0]; // blank = auto
        KeystoreEngine.validate(r);

        r.password = "12345678".toCharArray(); // exact 8-char minimum
        KeystoreEngine.validate(r);
    }

    @Test
    void rsa4096Works() throws Exception {
        KeystoreEngine.Request r = req();
        r.keySize = 4096;
        long t = System.nanoTime();
        KeystoreEngine.Result res = KeystoreEngine.generate(r);
        System.out.println("RSA-4096 generation took " + (System.nanoTime() - t) / 1_000_000 + " ms (desktop CPU)");
        X509Certificate c = (X509Certificate) openWithJdk(res.p12, res.passwordCopy()).getCertificate("release");
        assertEquals(4096, ((RSAPublicKey) c.getPublicKey()).getModulus().bitLength());
    }

    @Test
    void sanitizeAliasHandlesEdgeCases() {
        assertEquals("", BundleWriter.sanitizeAlias(null));
        assertEquals("", BundleWriter.sanitizeAlias("   "));
        assertEquals("", BundleWriter.sanitizeAlias("...---___"));
        assertEquals("upload-release", BundleWriter.sanitizeAlias("  upload-release  "));
        assertEquals("foo_bar", BundleWriter.sanitizeAlias("../foo/bar.."));
    }

    // ------------------------------------------------------------ helpers

    private static Map<String, byte[]> unzip(KeystoreEngine.Result res, boolean withPassword) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        BundleWriter.writeZip(res, withPassword, bos);
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(bos.toByteArray()))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) out.put(e.getName(), z.readAllBytes());
        }
        return out;
    }

    private static List<String> sorted(Map<String, byte[]> m) {
        List<String> l = new ArrayList<>(m.keySet());
        java.util.Collections.sort(l);
        return l;
    }

    private static String colon(byte[] d) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length; i++) sb.append(i > 0 ? ":" : "").append(String.format("%02X", d[i]));
        return sb.toString();
    }
}
