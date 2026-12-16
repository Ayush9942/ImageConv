# ImageConv R8 / ProGuard optimization rules (AGP 9 R8 Full Mode)
# Keeps all reflection-loaded classes, constructors, JCA providers, and runtime essentials
# for ViewModels, PDFBox-Android, FontBox, BouncyCastle, AndroidSVG, ML Kit OCR, and Coroutines
# while still shrinking unused bloat for a compact Release APK.

# App entrypoints, ViewModels (AndroidViewModelFactory uses reflection), & Local Crash/Dev Logger
-keep class com.example.ImageConvApplication { *; }
-keep class com.example.MainActivity { *; }
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
    <init>(android.app.Application, ...);
}
-keep class com.example.logging.** { *; }

# Keep Kotlin Enum synthetic methods & names for Compose state & log serialization
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# AndroidX Startup & Lifecycle Initializers (loaded via AndroidManifest meta-data reflection)
-keep class * extends androidx.startup.Initializer {
    <init>();
}
-keepnames class androidx.lifecycle.** { *; }

# PDFBox-Android & FontBox (loads Standard14 fonts, AFM tables, filters, & encryption handlers dynamically)
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# BouncyCastle JCA Provider & Crypto (BouncyCastleProvider registers algorithms via Class.forName + AlgorithmProvider)
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.crypto.** { *; }
-keep class org.bouncycastle.asn1.** { *; }
-keep class org.bouncycastle.util.** { *; }
-dontwarn org.bouncycastle.**

# AndroidSVG
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**

# ML Kit Text Recognition, ComponentDiscovery, & Google Play Services / DataTransport
-keep class com.google.mlkit.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-keep class * implements com.google.android.datatransport.runtime.backends.BackendFactory { *; }
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.firebase.**

# Kotlin Coroutines ServiceLoader dispatchers
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# ExifInterface
-keep class androidx.exifinterface.media.ExifInterface { *; }

# Kyant AndroidLiquidGlass (Backdrop)
-dontwarn com.kyant.backdrop.**
-dontwarn com.kyant.shapes.**

# Preserve annotations, generics, inner classes, and readable crash stack traces
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
