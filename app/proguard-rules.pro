# TapGo release shrinking rules.

# kotlinx.serialization: keep generated serializers for our model classes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class io.github.kingofflame.tapgo.core.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.kingofflame.tapgo.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.kingofflame.tapgo.core.**$$serializer { *; }

# The accessibility service is referenced from the manifest (kept by AAPT), listed for clarity.
-keep class io.github.kingofflame.tapgo.automation.TapGoAccessibilityService { *; }
