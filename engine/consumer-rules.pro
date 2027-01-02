# Consumer ProGuard rules for :engine
# Preserve View constructors used in XML/Compose AndroidView
-keepclassmembers class com.aex.gekka.engine.shader.GekkaViewfinderSurface {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}
