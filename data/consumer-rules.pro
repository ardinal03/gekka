# Consumer ProGuard / R8 rules for :data Gson catalog serialization DTOs
-keepattributes Signature
-keep class com.aex.gekka.data.local.PresetCatalogSnapshotDto { *; }
-keep class com.aex.gekka.data.local.CameraPresetDto { *; }
-keep class com.aex.gekka.data.local.ColorGradeParamsDto { *; }
-keep class com.aex.gekka.data.local.HardwareRecipeDto { *; }
