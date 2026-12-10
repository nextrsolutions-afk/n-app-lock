# Keep useful source locations in obfuscated crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve Kotlin/Java runtime metadata used by reflection and libraries.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Do not log or expose local variable debug metadata in release builds.
# AndroidX, Compose and Kotlin libraries publish their own consumer rules.
