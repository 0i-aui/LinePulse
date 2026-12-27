# Release minification (R8) is enabled in app/build.gradle.kts.
# Keep domain data models intact for reliable debugging/stack traces if needed.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep coroutine exception handler and debug metadata clean.
-dontwarn java.lang.invoke.**
