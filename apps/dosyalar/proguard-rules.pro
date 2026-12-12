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
