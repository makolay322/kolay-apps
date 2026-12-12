# Keep kotlinx.serialization models & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class app.kolay.fit.model.**$$serializer { *; }
-keepclassmembers class app.kolay.fit.model.** {
    *** Companion;
}
-keepclasseswithmembers class app.kolay.fit.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class app.kolay.fit.model.** { *; }

# Keep WorkManager worker
-keep class app.kolay.fit.notifications.MotivationWorker {
    public <init>(...);
}
