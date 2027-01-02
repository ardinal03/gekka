# Gekka v1.0.0 R8 / ProGuard rules
# kotlinx.serialization ships its own consumer ProGuard rules; no broad reflection -keep rules needed.

# Strip verbose/debug/info Timber logs in release builds while retaining w/e
-assumenosideeffects class timber.log.Timber {
    public static void v(...);
    public static void d(...);
    public static void i(...);
}
-assumenosideeffects class timber.log.Timber$Forest {
    public void v(...);
    public void d(...);
    public void i(...);
}
