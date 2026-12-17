# R8 is disabled for release (see build.gradle.kts). Rules kept for when it is enabled.
-keep class com.pico.spatial.** { *; }
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.lennie.exploded.** { *** Companion; }
-keepclasseswithmembers class com.lennie.exploded.** { kotlinx.serialization.KSerializer serializer(...); }
