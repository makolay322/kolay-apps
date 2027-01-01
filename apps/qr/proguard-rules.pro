-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

-keep class io.github.makolay322.qr.data.** { *; }
-keep class io.github.makolay322.core.update.UpdateManifest { *; }
-keep class io.github.makolay322.core.update.UpdateManifest$** { *; }

# Accessed from native code.
-keep class zxingcpp.** { *; }
