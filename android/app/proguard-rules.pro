# JSch lädt Algorithmen per Reflection über ihren Klassennamen.
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
# Bouncy Castle (Ed25519/Curve25519 für JSch)
-keep class org.bouncycastle.math.ec.rfc8032.** { *; }
-keep class org.bouncycastle.math.ec.rfc7748.** { *; }
-keep class org.bouncycastle.crypto.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.newsclub.net.unix.**
-dontwarn com.sun.jna.**
-dontwarn javax.naming.**

# Brücke zwischen Terminal-WebView und App
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
