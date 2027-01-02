# Consumer ProGuard rules for :engine
# Preserve Hilt/Dagger entry points & View constructors used in XML/Compose AndroidView
-keepclassmembers class com.aex.gekka.engine.shader.GekkaViewfinderSurface {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class com.aex.gekka.engine.di.** { *; }
-keep class * implements com.aex.gekka.domain.repository.CameraGateway { *; }
-keep class * implements com.aex.gekka.domain.repository.VideoRecorderGateway { *; }
