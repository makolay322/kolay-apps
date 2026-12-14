# smbj (Samba): its event bus (mbassador) finds @Handler methods by reflection, so those methods (and their annotations) and the
# bus itself are kept; the rest of smbj/asn-one has no reflection of its own (only SmbConfig's default Kerberos factory, which is
# replaced by NtlmAuthenticator) and is shrunk like any code (~300 KB less dex). BouncyCastle is used only through smbj's direct
# calls (BCSecurityProvider, no JCA lookup), so R8 may shrink it. Kerberos/GSS and slf4j bindings are absent on Android.
-keepclassmembers class * { @net.engio.mbassy.listener.Handler <methods>; }
-keepattributes *Annotation*
-keep class net.engio.mbassy.** { *; }
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn javax.el.**
-dontwarn org.slf4j.**

# Public ABI of the optional, hash-pinned Toolkit Office reader.
-keep public class app.kolay.app.viewer.LegacyOffice** { public *; }
-keep public interface app.kolay.app.viewer.LegacyOffice$Provider { *; }
-keep public class app.kolay.app.viewer.Docx** { public *; }
-keep public class app.kolay.app.viewer.Sheet { public *; }
-keep class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { public <init>(...); }
# Optional PDFBox certificate encryption and JPEG 2000 decoders, unused by text and outline reads.
-dontwarn org.bouncycastle.cert.X509CertificateHolder
-dontwarn org.bouncycastle.cms.**
-dontwarn com.gemalto.jp2.JP2Decoder
