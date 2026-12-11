-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

# App data models & core updater manifest (kotlinx.serialization)
-keep class io.github.makolay322.scan.data.** { *; }
-keep class io.github.makolay322.core.update.UpdateManifest { *; }
-keep class io.github.makolay322.core.update.UpdateManifest$** { *; }

# Tesseract4Android & Leptonica: native JNI looks up classes, fields and callbacks by name.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# LiteRT (TensorFlow Lite): native JNI bridge classes and annotations.
-keep class org.tensorflow.lite.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn org.tensorflow.lite.**

# PdfBox-Android: AAR broad keep rules are ignored in build.gradle.kts; keep only reflective SecurityHandler constructors.
-keep class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { public <init>(...); }
-keep class com.tom_roush.pdfbox.pdmodel.encryption.StandardSecurityHandler { *; }
-dontwarn org.bouncycastle.**
-dontwarn com.gemalto.jp2.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
