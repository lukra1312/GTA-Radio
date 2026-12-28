# Only remove unused code. Readable names keep the diagnosis reports useful, and Ipv4Fallback compares class names.
-dontobfuscate

# The YouTube access relies on serialization, service lookups and a JavaScript engine that no automatic test covers, so they stay complete.
-keep class app.frequencymobile.radio.** { *; }
-keep class com.metrolist.** { *; }
-keep class meow.nyx.quackjs.** { *; }
-keep class io.ktor.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Not part of Android. Ktor only uses these to detect a desktop debugger.
-dontwarn java.lang.management.**
