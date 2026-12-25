# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.mechpuzzle.sim.model.**$$serializer { *; }
-keepclassmembers class com.mechpuzzle.sim.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.mechpuzzle.sim.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
