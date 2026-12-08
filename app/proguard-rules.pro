# ImageConv R8 / ProGuard optimization rules
# Keeps reflection-loaded classes for PDFBox-Android, BouncyCastle PDF encryption,
# AndroidSVG, and Play Services ML Kit OCR while aggressively shrinking unused code.

# PDFBox-Android & FontBox
-keep class com.tom_roush.pdfbox.pdmodel.encryption.** { *; }
-keep class com.tom_roush.pdfbox.filter.** { *; }
-keep class com.tom_roush.pdfbox.android.PDFBoxResourceLoader { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# BouncyCastle (keep only JCA provider & standard AES/RC4/SHA/MD5 used by PDFBox encryption)
-keep class org.bouncycastle.jce.provider.BouncyCastleProvider { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.ARC4** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.MD5** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA1** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA256** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA384** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA512** { *; }
-dontwarn org.bouncycastle.**

# AndroidSVG
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**

# ML Kit Text Recognition (Play Services)
-keep class com.google.mlkit.vision.text.** { *; }
-dontwarn com.google.mlkit.**

# ExifInterface
-keep class androidx.exifinterface.media.ExifInterface { *; }

# Kyant AndroidLiquidGlass (Backdrop)
-dontwarn com.kyant.backdrop.**
-dontwarn com.kyant.shapes.**

# Keep AndroidX / Compose runtime essentials and crash report stack trace info
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
