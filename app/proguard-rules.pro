# Opening the notification shade uses a hidden system API through reflection.
# Nothing in this app is reflected on, so no keep rules are needed yet.

# Full edition: the Claude API client (AI sorting) maps JSON with Jackson through reflection.
# Only the classes the app reaches stay (allowshrinking); those keep their names and members,
# so Jackson still finds them. Keeping the whole SDK made the full APK 40 MB bigger.
-keep,allowshrinking class com.anthropic.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepclassmembers class * extends com.fasterxml.jackson.databind.JsonDeserializer { <init>(); }
-keepclassmembers class * extends com.fasterxml.jackson.databind.JsonSerializer { <init>(); }
-keep class kotlin.Metadata { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-dontwarn com.anthropic.**
-dontwarn com.fasterxml.jackson.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn kotlin.reflect.**
-dontwarn java.beans.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.auto.value.**
-dontwarn io.opentelemetry.**
-dontwarn com.github.victools.**
-dontwarn java.lang.reflect.AnnotatedType
-dontwarn java.lang.reflect.AnnotatedParameterizedType
