# Consumer ProGuard rules for :engine
# Preserve Hilt/Dagger entry points & View constructors used in XML/Compose AndroidView
-keepclassmembers class com.aex.gekka.engine.shader.GekkaViewfinderSurface {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class com.aex.gekka.engine.di.** { *; }
-keep class * extends com.aex.gekka.domain.camera.CameraGateway { *; }
-keep class * extends com.aex.gekka.domain.video.VideoRecorderGateway { *; }
