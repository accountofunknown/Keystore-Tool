// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool.engine;

import org.bouncycastle.asn1.DERBMPString;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.X500NameBuilder;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.OutputEncryptor;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.PKCS12PfxPdu;
import org.bouncycastle.pkcs.PKCS12PfxPduBuilder;
import org.bouncycastle.pkcs.PKCS12SafeBag;
import org.bouncycastle.pkcs.PKCS12SafeBagBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS12SafeBagBuilder;
import org.bouncycastle.pkcs.jcajce.JcePKCSPBEOutputEncryptorBuilder;
import org.bouncycastle.pkcs.jcajce.JcePKCS12MacCalculatorBuilder;
import org.bouncycastle.util.encoders.Base64;

import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Date;
import javax.security.auth.x500.X500Principal;

/**
 * Offline replacement for {@code keytool -genkeypair} (RSA, self-signed, modern PKCS12).
 *
 * Key pair  : platform "RSA" KeyPairGenerator (Conscrypt on Android, exportable software key).
 * Certificate and PKCS12 writing: bundled Bouncy Castle, passed as an explicit Provider instance
 * (never looked up by name, so Android's stripped built-in "BC" is not involved).
 * PKCS12 encryption: PBES2 + AES-256-CBC + PBKDF2-HMAC-SHA256 (100,000 iterations) with HmacSHA256 MAC,
 * matching modern JDK 17/21 keytool defaults.
 *
 * Uses only APIs available on Android API 24 (no java.time, java.util.Base64, HexFormat, java.nio.file,
 * List.of/Map.of, String.repeat...). scripts/check-android-api.sh enforces this.
 */
public final class KeystoreEngine {

    public static final class Request {
        public String alias = "";
        /** Typed password; null or empty means "generate a random one". */
        public char[] password = null;
        public String commonName = "";
        public String organization = "";
        public String country = "";
        public String orgUnit = "";
        public String locality = "";
        public String state = "";
        public int validityDays = 10000;
        public int keySize = 4096;
    }

    public static final class Result {
        public final byte[] p12;
        public final String certificateInfo;
        public final String certificatePem;
        public final String sha1;
        public final String sha256;
        public final String alias;
        public final boolean passwordWasGenerated;
        private final char[] password;

        Result(
                byte[] p12,
                char[] password,
                boolean generated,
                String alias,
                String info,
                String pem,
                String sha1,
                String sha256
        ) {
            this.p12 = p12;
            this.password = password;
            this.passwordWasGenerated = generated;
            this.alias = alias;
            this.certificateInfo = info;
            this.certificatePem = pem;
            this.sha1 = sha1;
            this.sha256 = sha256;
        }

        /** Single-line Base64 of the PKCS12 bytes, computed on demand so no extra copy lingers before export. */
        public String base64() {
            return Base64.toBase64String(p12); // BC encoder: java.util.Base64 needs API 26
        }

        /** A copy; the caller should wipe it after use. */
        public char[] passwordCopy() {
            return Arrays.copyOf(password, password.length);
        }

        /** Password as bytes (validate() guarantees printable ASCII, so ASCII == UTF-8). No String is created,
         *  so nothing immutable is left on the heap. The caller should zero the array after use. */
        public byte[] passwordUtf8() {
            byte[] b = new byte[password.length];
            for (int i = 0; i < password.length; i++) b[i] = (byte) password[i];
            return b;
        }

        /** Zero sensitive password and keystore bytes held by this result. Call when leaving or clearing. */
        public void wipe() {
            Arrays.fill(password, '\0');
            Arrays.fill(p12, (byte) 0);
        }
    }

    /** One shared instance (reused by KeystoreInspector). Never registered globally in Security. */
    static final Provider BC = new BouncyCastleProvider();

    private static final int PBKDF2_ITERATIONS = 100_000;
    private static final AlgorithmIdentifier PRF_HMAC_SHA256 =
            new AlgorithmIdentifier(PKCSObjectIdentifiers.id_hmacWithSHA256, DERNull.INSTANCE);

    private static final int[] KEY_SIZES = {2048, 3072, 4096};
    private static final int MAX_VALIDITY_DAYS = 36500;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private KeystoreEngine() {}

    // ---------------------------------------------------------------- validation

    public static void validate(Request r) throws ValidationException {
        r.alias = trim(r.alias);
        r.commonName = trim(r.commonName);
        r.organization = trim(r.organization);
        r.country = trim(r.country);
        r.orgUnit = trim(r.orgUnit);
        r.locality = trim(r.locality);
        r.state = trim(r.state);

        required("alias", r.alias, 64, "Key alias");
        for (int i = 0; i < r.alias.length(); i++) {
            if (Character.isSurrogate(r.alias.charAt(i))) {
                throw new ValidationException("alias",
                        "Key alias cannot contain emojis or supplementary Unicode characters");
            }
        }
        required("commonName", r.commonName, 64, "Common name (CN)");
        required("organization", r.organization, 64, "Organization (O)");
        if (!r.country.matches("[A-Za-z]{2}")) {
            throw new ValidationException("country", "Country must be exactly 2 letters (e.g. IN)");
        }
        optional("orgUnit", r.orgUnit, 64, "Organizational unit (OU)");
        optional("locality", r.locality, 64, "City (L)");
        optional("state", r.state, 128, "State (ST)");

        if (r.validityDays < 1 || r.validityDays > MAX_VALIDITY_DAYS) {
            throw new ValidationException("validityDays", "Validity must be 1 to " + MAX_VALIDITY_DAYS + " days");
        }
        boolean sizeOk = false;
        for (int s : KEY_SIZES) sizeOk |= (s == r.keySize);
        if (!sizeOk) {
            throw new ValidationException("keySize", "Key size must be 2048, 3072 or 4096");
        }
        if (r.password != null && r.password.length > 0) {
            if (r.password.length < MIN_PASSWORD_LENGTH) {
                throw new ValidationException("password",
                        "Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
            }
            for (char c : r.password) {
                if (c < 0x20 || c > 0x7E) {
                    throw new ValidationException("password",
                            "Password may only contain printable ASCII (other characters break some signing tools)");
                }
            }
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static void required(String field, String v, int max, String label) throws ValidationException {
        if (v.isEmpty()) throw new ValidationException(field, label + " is required");
        optional(field, v, max, label);
    }

    private static void optional(String field, String v, int max, String label) throws ValidationException {
        if (v.length() > max) throw new ValidationException(field, label + " must be at most " + max + " characters");
        for (int i = 0; i < v.length(); i++) {
            if (Character.isISOControl(v.charAt(i))) {
                throw new ValidationException(field, label + " contains a control character");
            }
        }
    }

    // ---------------------------------------------------------------- generation

    /** Blocking and CPU heavy (RSA-4096 can take 30 s or more on a budget phone): call off the main thread. */
    public static Result generate(Request r) throws ValidationException, GeneralSecurityException, IOException {
        validate(r);
        SecureRandom rng = new SecureRandom();
        Provider bc = BC;

        boolean generated = r.password == null || r.password.length == 0;
        char[] pw = generated ? randomHex(rng, 16) : Arrays.copyOf(r.password, r.password.length);
        byte[] p12 = null;

        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(r.keySize, rng);
            KeyPair kp = kpg.generateKeyPair();

            X500Name name = buildName(r);
            BigInteger serial = new BigInteger(127, rng).add(BigInteger.ONE);
            long now = System.currentTimeMillis();
            Date notBefore = new Date(now);
            Date notAfter = new Date(now + r.validityDays * 86_400_000L);

            JcaX509ExtensionUtils extUtils = new JcaX509ExtensionUtils();
            JcaX509v3CertificateBuilder cb =
                    new JcaX509v3CertificateBuilder(name, serial, notBefore, notAfter, name, kp.getPublic());
            cb.addExtension(Extension.subjectKeyIdentifier, false,
                    extUtils.createSubjectKeyIdentifier(kp.getPublic()));
            ContentSigner signer = new JcaContentSignerBuilder("SHA384withRSA")
                    .setProvider(bc).build(kp.getPrivate());
            X509Certificate cert = new JcaX509CertificateConverter()
                    .setProvider(bc).getCertificate(cb.build(signer));
            cert.verify(kp.getPublic()); // self-check before we hand anything out

            p12 = writeModernPkcs12(r.alias, kp, cert, extUtils, pw);

            String sha1 = fingerprint("SHA-1", cert);
            String sha256 = fingerprint("SHA-256", cert);
            String info = describe(r, cert, sha1, sha256);
            String pem = toPem(cert);
            return new Result(p12, pw, generated, r.alias, info, pem, sha1, sha256);
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            Arrays.fill(pw, '\0');
            if (p12 != null) Arrays.fill(p12, (byte) 0);
            throw e;
        } catch (Exception e) { // BC operator exceptions
            Arrays.fill(pw, '\0');
            if (p12 != null) Arrays.fill(p12, (byte) 0);
            throw new GeneralSecurityException(e);
        }
    }

    /**
     * Writes a PKCS12 archive using modern PBES2 + AES-256-CBC + PBKDF2-HMAC-SHA256
     * (100,000 iterations) for both private key and certificate bags, plus an HmacSHA256 MAC.
     */
    private static byte[] writeModernPkcs12(
            String alias,
            KeyPair kp,
            X509Certificate cert,
            JcaX509ExtensionUtils extUtils,
            char[] pw
    ) throws Exception {
        OutputEncryptor keyEncryptor = new JcePKCSPBEOutputEncryptorBuilder(NISTObjectIdentifiers.id_aes256_CBC)
                .setPRF(PRF_HMAC_SHA256)
                .setProvider(BC)
                .setIterationCount(PBKDF2_ITERATIONS)
                .build(pw);

        OutputEncryptor certEncryptor = new JcePKCSPBEOutputEncryptorBuilder(NISTObjectIdentifiers.id_aes256_CBC)
                .setPRF(PRF_HMAC_SHA256)
                .setProvider(BC)
                .setIterationCount(PBKDF2_ITERATIONS)
                .build(pw);

        PKCS12SafeBagBuilder certBagBuilder = new JcaPKCS12SafeBagBuilder(cert);
        certBagBuilder.addBagAttribute(PKCSObjectIdentifiers.pkcs_9_at_friendlyName, new DERBMPString(alias));
        certBagBuilder.addBagAttribute(PKCSObjectIdentifiers.pkcs_9_at_localKeyId,
                extUtils.createSubjectKeyIdentifier(kp.getPublic()));

        PKCS12SafeBagBuilder keyBagBuilder = new JcaPKCS12SafeBagBuilder(kp.getPrivate(), keyEncryptor);
        keyBagBuilder.addBagAttribute(PKCSObjectIdentifiers.pkcs_9_at_friendlyName, new DERBMPString(alias));
        keyBagBuilder.addBagAttribute(PKCSObjectIdentifiers.pkcs_9_at_localKeyId,
                extUtils.createSubjectKeyIdentifier(kp.getPublic()));

        PKCS12PfxPduBuilder pfxBuilder = new PKCS12PfxPduBuilder();
        pfxBuilder.addEncryptedData(certEncryptor, new PKCS12SafeBag[]{certBagBuilder.build()});
        pfxBuilder.addData(keyBagBuilder.build());

        JcePKCS12MacCalculatorBuilder macBuilder = new JcePKCS12MacCalculatorBuilder(NISTObjectIdentifiers.id_sha256)
                .setProvider(BC)
                .setIterationCount(PBKDF2_ITERATIONS);

        PKCS12PfxPdu pfx = pfxBuilder.build(macBuilder, pw);
        return pfx.getEncoded();
    }

    /** Encodes the public X.509 certificate in standard 64-column PEM format (for Play Console upload key). */
    public static String toPem(X509Certificate cert) throws GeneralSecurityException {
        String b64 = Base64.toBase64String(cert.getEncoded());
        StringBuilder sb = new StringBuilder(b64.length() + 80);
        sb.append("-----BEGIN CERTIFICATE-----\n");
        for (int i = 0; i < b64.length(); i += 64) {
            sb.append(b64, i, Math.min(i + 64, b64.length())).append('\n');
        }
        sb.append("-----END CERTIFICATE-----\n");
        return sb.toString();
    }

    /** RDNs are encoded general-to-specific (C first), like keytool, so tools print CN first. */
    private static X500Name buildName(Request r) {
        X500NameBuilder b = new X500NameBuilder(BCStyle.INSTANCE);
        b.addRDN(BCStyle.C, r.country.toUpperCase(java.util.Locale.ROOT));
        if (!r.state.isEmpty()) b.addRDN(BCStyle.ST, r.state);
        if (!r.locality.isEmpty()) b.addRDN(BCStyle.L, r.locality);
        b.addRDN(BCStyle.O, r.organization);
        if (!r.orgUnit.isEmpty()) b.addRDN(BCStyle.OU, r.orgUnit);
        b.addRDN(BCStyle.CN, r.commonName);
        return b.build();
    }

    private static char[] randomHex(SecureRandom rng, int bytes) {
        byte[] raw = new byte[bytes];
        rng.nextBytes(raw);
        char[] out = new char[bytes * 2];
        for (int i = 0; i < bytes; i++) {
            out[2 * i] = HEX[(raw[i] >> 4) & 0xF];
            out[2 * i + 1] = HEX[raw[i] & 0xF];
        }
        Arrays.fill(raw, (byte) 0);
        return out;
    }

    public static String fingerprint(String algorithm, X509Certificate cert) throws GeneralSecurityException {
        byte[] d = MessageDigest.getInstance(algorithm).digest(cert.getEncoded());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length; i++) {
            if (i > 0) sb.append(':');
            sb.append(Character.toUpperCase(HEX[(d[i] >> 4) & 0xF])).append(Character.toUpperCase(HEX[d[i] & 0xF]));
        }
        return sb.toString();
    }

    private static String describe(Request r, X509Certificate cert, String sha1, String sha256) {
        PublicKey pk = cert.getPublicKey();
        int bits = pk instanceof RSAPublicKey ? ((RSAPublicKey) pk).getModulus().bitLength() : 0;
        String dn = cert.getSubjectX500Principal().getName(X500Principal.RFC2253);
        return "Keystore type: PKCS12 (PBES2 / AES-256-CBC / HmacSHA256)\n"
                + "Alias name: " + r.alias + "\n"
                + "Owner: " + dn + "\n"
                + "Issuer: " + cert.getIssuerX500Principal().getName(X500Principal.RFC2253) + "\n"
                + "Serial number: " + cert.getSerialNumber().toString(16).toUpperCase(java.util.Locale.ROOT) + "\n"
                + "Valid from: " + cert.getNotBefore() + "\n"
                + "Valid until: " + cert.getNotAfter() + "\n"
                + "Certificate fingerprints:\n"
                + "  SHA1: " + sha1 + "\n"
                + "  SHA256: " + sha256 + "\n"
                + "Signature algorithm: " + cert.getSigAlgName() + "\n"
                + "Subject public key: RSA " + bits + "-bit\n";
    }
}
