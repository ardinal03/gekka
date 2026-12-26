# Noctis R8 / ProGuard rules

# Preserve generic type signatures & metadata for Gson 2.15.0 reflection
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses, EnclosingMethod

# Keep all Gson-serialized catalog snapshots and domain model data classes & enums
-keep class com.aex.noctis.data.local.PresetCatalogSnapshot { *; }
-keep class com.aex.noctis.domain.model.** { *; }
-keepclassmembers enum com.aex.noctis.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
