# Gekka v1.0.0 R8 / ProGuard rules

# Preserve generic type signatures & metadata for Gson 2.15.0 reflection
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses, EnclosingMethod

# Keep all Gson-serialized catalog DTOs and domain model data classes & enums
-keep class com.aex.gekka.data.local.*Dto { *; }
-keep class com.aex.gekka.domain.model.** { *; }
-keepclassmembers enum com.aex.gekka.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
