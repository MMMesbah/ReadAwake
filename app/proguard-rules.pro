# ReadAwake ProGuard / R8 rules

# Keep app entry points, services, Quick Settings tile, AppWidget provider, and PDF components
-keep public class com.readawake.app.ReadAwakeApplication
-keep public class com.readawake.app.MainActivity
-keep public class com.readawake.app.service.KeepAwakeService
-keep public class com.readawake.app.tile.ReadAwakeTileService
-keep public class com.readawake.app.widget.ReadAwakeWidgetProvider
-keep class com.readawake.app.pdf.** { *; }

# Keep AndroidViewModel constructors instantiated via reflection by ViewModelProvider
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# Preserve Kotlin metadata and coroutines internals used safely at runtime
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
