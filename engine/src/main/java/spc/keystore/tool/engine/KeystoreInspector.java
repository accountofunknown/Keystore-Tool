// SPDX-FileCopyrightText: 2026 Shashank Vishwanath Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool.engine;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.pkcs.PKCS12PfxPdu;
import org.bouncycastle.util.encoders.Base64;

/**
 * Read-only look inside an existing PKCS12 keystore (made by this app, keytool on any JDK, or Android Studio).
 * Never returns private key material. Same Android API 24 rules as KeystoreEngine.
 */
public final class KeystoreInspector {

    public static final class Entry {
        public final String alias;
        public final boolean isKeyEntry;
        /** True if the private key could be unlocked with the same password (the usual keytool/Gradle setup). */
        public final boolean keyUnlocksWithStorePassword;
        /** True if the outer PKCS12 MAC uses SHA-256 (modern PBES2/JDK 17+); false for legacy SHA-1 MACs. */
        public final boolean usesModernSha256Mac;
        public final String subject, issuer, serialHex, sigAlgorithm, keyDescription;
        public final Date notBefore, notAfter;
        public final String sha1, sha256;
        public final String certificatePem;

        Entry(
                String alias,
                boolean isKeyEntry,
                boolean keyUnlocks,
                boolean usesModernSha256Mac,
                X509Certificate c,
                String sha1,
                String sha256,
                String certificatePem
        ) {
            this.alias = alias;
            this.isKeyEntry = isKeyEntry;
            this.keyUnlocksWithStorePassword = keyUnlocks;
            this.usesModernSha256Mac = usesModernSha256Mac;
            this.subject = c.getSubjectX500Principal().getName(X500Principal.RFC2253);
            this.issuer = c.getIssuerX500Principal().getName(X500Principal.RFC2253);
            this.serialHex = c.getSerialNumber().toString(16);
            this.sigAlgorithm = c.getSigAlgName();
            PublicKey pk = c.getPublicKey();
            this.keyDescription = pk instanceof RSAPublicKey
                    ? "RSA " + ((RSAPublicKey) pk).getModulus().bitLength() + "-bit" : pk.getAlgorithm();
            this.notBefore = c.getNotBefore();
            this.notAfter = c.getNotAfter();
            this.sha1 = sha1;
            this.sha256 = sha256;
            this.certificatePem = certificatePem;
        }
    }

    private KeystoreInspector() {}

    /** API 24-safe single-line Base64 encoder for copying an inspected .p12 as a CI secret. */
    public static String toBase64(byte[] p12) {
        return Base64.toBase64String(p12);
    }

    /**
     * @throws IOException wrong password or corrupted/non-PKCS12 file (the two cannot be told apart reliably)
     */
    public static List<Entry> inspect(byte[] p12, char[] password) throws IOException, GeneralSecurityException {
        KeyStore ks = KeyStore.getInstance("PKCS12", KeystoreEngine.BC);
        ks.load(new ByteArrayInputStream(p12), password);
        boolean modernMac = hasSha256Mac(p12);
        List<Entry> out = new ArrayList<>();
        for (String alias : Collections.list(ks.aliases())) {
            Certificate cert = ks.getCertificate(alias);
            if (!(cert instanceof X509Certificate)) continue;
            X509Certificate c = (X509Certificate) cert;
            boolean isKey = ks.isKeyEntry(alias);
            boolean unlocks = false;
            if (isKey) {
                try {
                    Key k = ks.getKey(alias, password);
                    unlocks = k != null;
                } catch (GeneralSecurityException | RuntimeException e) {
                    unlocks = false;
                }
            }
            out.add(new Entry(
                    alias,
                    isKey,
                    unlocks,
                    modernMac,
                    c,
                    KeystoreEngine.fingerprint("SHA-1", c),
                    KeystoreEngine.fingerprint("SHA-256", c),
                    KeystoreEngine.toPem(c)
            ));
        }
        return out;
    }

    private static boolean hasSha256Mac(byte[] p12) {
        try {
            PKCS12PfxPdu pdu = new PKCS12PfxPdu(p12);
            AlgorithmIdentifier macAlg = pdu.getMacAlgorithmID();
            return macAlg != null && NISTObjectIdentifiers.id_sha256.equals(macAlg.getAlgorithm());
        } catch (Exception ignored) {
            return false;
        }
    }
}
