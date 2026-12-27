# Bouncy Castle registers algorithms and ASN.1/PKCS12/CMS handlers reflectively,
# so R8 must keep these packages intact when minification is enabled.
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.asn1.** { *; }
-keep class org.bouncycastle.pkcs.** { *; }
-keep class org.bouncycastle.cert.** { *; }
-keep class org.bouncycastle.cms.** { *; }
-keep class org.bouncycastle.operator.** { *; }
-dontwarn javax.naming.**
-dontwarn org.bouncycastle.**
