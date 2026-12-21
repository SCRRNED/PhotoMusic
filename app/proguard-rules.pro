# Minimal Editör R8 rules.
# Media3, ExoPlayer, Compose and AndroidX ship their own consumer rules.
# These keep annotations used by Media3/Guava reflection and silence optional deps.
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
