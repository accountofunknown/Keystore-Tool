// SPDX-FileCopyrightText: 2026 Shashank Poojari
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
import java.security.interfaces.DSAPublicKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import javax.security.auth.Destroyable;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers;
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
        /** Detected outer PKCS12 MAC digest algorithm ("SHA-256", "SHA-384", "SHA-512", "SHA-1", or "Unknown"). */
        public final String macAlgorithm;
        /** True if the outer PKCS12 MAC uses a modern SHA-2 digest (SHA-256, SHA-384, or SHA-512). */
        public final boolean usesModernMac;
        public final String subject, issuer, serialHex, sigAlgorithm, keyDescription;
        public final Date notBefore, notAfter;
        public final String sha1, sha256;
        public final String certificatePem;

        Entry(
                String alias,
                boolean isKeyEntry,
                boolean keyUnlocks,
                String macAlgorithm,
                boolean usesModernMac,
                X509Certificate c,
                String sha1,
                String sha256,
                String certificatePem
        ) {
            this.alias = alias;
            this.isKeyEntry = isKeyEntry;
            this.keyUnlocksWithStorePassword = keyUnlocks;
            this.macAlgorithm = macAlgorithm;
            this.usesModernMac = usesModernMac;
            this.subject = c.getSubjectX500Principal().getName(X500Principal.RFC2253);
            this.issuer = c.getIssuerX500Principal().getName(X500Principal.RFC2253);
            this.serialHex = c.getSerialNumber().toString(16).toUpperCase(java.util.Locale.ROOT);
            this.sigAlgorithm = c.getSigAlgName();
            this.keyDescription = describePublicKey(c.getPublicKey());
            this.notBefore = c.getNotBefore();
            this.notAfter = c.getNotAfter();
            this.sha1 = sha1;
            this.sha256 = sha256;
            this.certificatePem = certificatePem;
        }
    }

    private KeystoreInspector() {}

    private static String describePublicKey(PublicKey pk) {
        if (pk instanceof RSAPublicKey) {
            return "RSA " + ((RSAPublicKey) pk).getModulus().bitLength() + "-bit";
        }
        if (pk instanceof ECPublicKey) {
            java.security.spec.ECParameterSpec params = ((ECPublicKey) pk).getParams();
            if (params == null || params.getOrder() == null) return "ECDSA";
            int bits = params.getOrder().bitLength();
            if (bits == 256) return "ECDSA P-256";
            if (bits == 384) return "ECDSA P-384";
            if (bits == 521) return "ECDSA P-521";
            return "ECDSA " + bits + "-bit";
        }
        if (pk instanceof DSAPublicKey) {
            java.security.interfaces.DSAParams params = ((DSAPublicKey) pk).getParams();
            if (params == null || params.getP() == null) return "DSA";
            return "DSA " + params.getP().bitLength() + "-bit";
        }
        return pk.getAlgorithm();
    }

    /** API 24-safe single-line Base64 encoder for copying an inspected .p12 as a CI secret. */
    public static String toBase64(byte[] p12) {
        return Base64.toBase64String(p12);
    }

    /**
     * @throws IOException wrong password or corrupted/non-PKCS12 file (the two cannot be told apart reliably)
     */
    public static List<Entry> inspect(byte[] p12, char[] password) throws IOException, GeneralSecurityException {
        if (p12 == null || p12.length == 0) {
            throw new IOException("Empty keystore");
        }
        KeyStore ks = KeyStore.getInstance("PKCS12", KeystoreEngine.BC);
        ks.load(new ByteArrayInputStream(p12), password);
        String macAlg = detectMacAlgorithm(p12);
        boolean modernMac = "SHA-256".equals(macAlg) || "SHA-384".equals(macAlg) || "SHA-512".equals(macAlg);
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
                    if (k instanceof Destroyable) {
                        try {
                            ((Destroyable) k).destroy();
                        } catch (Exception ignored) {
                            // Some JCE/Android RSA key implementations do not support destroy().
                        }
                    }
                } catch (GeneralSecurityException | RuntimeException e) {
                    unlocks = false;
                }
            }
            out.add(new Entry(
                    alias,
                    isKey,
                    unlocks,
                    macAlg,
                    modernMac,
                    c,
                    KeystoreEngine.fingerprint("SHA-1", c),
                    KeystoreEngine.fingerprint("SHA-256", c),
                    KeystoreEngine.toPem(c)
            ));
        }
        return out;
    }

    private static String detectMacAlgorithm(byte[] p12) {
        try {
            PKCS12PfxPdu pdu = new PKCS12PfxPdu(p12);
            AlgorithmIdentifier macAlg = pdu.getMacAlgorithmID();
            if (macAlg == null || macAlg.getAlgorithm() == null) return "Unknown";
            ASN1ObjectIdentifier oid = macAlg.getAlgorithm();
            if (NISTObjectIdentifiers.id_sha256.equals(oid)) return "SHA-256";
            if (NISTObjectIdentifiers.id_sha384.equals(oid)) return "SHA-384";
            if (NISTObjectIdentifiers.id_sha512.equals(oid)) return "SHA-512";
            if (OIWObjectIdentifiers.idSHA1.equals(oid)) return "SHA-1";
            return oid.getId();
        } catch (Exception ignored) {
            return "Unknown";
        }
    }
}
