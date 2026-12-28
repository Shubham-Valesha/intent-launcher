# R8/ProGuard rules for Intent Launcher.
#
# The app uses no reflection-based app code, so no keep rules are required for
# its own classes. AndroidX, Compose and DataStore ship their own consumer rules.

# Keep file names and line numbers so release crash reports stay readable.
# The deobfuscation mapping is written to app/build/outputs/mapping/release/.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Vosk binds native functions through JNA.
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn java.awt.**
