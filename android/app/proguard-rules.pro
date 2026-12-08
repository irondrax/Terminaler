# JSch lädt Algorithmen per Reflection über ihren Klassennamen.
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**

# Bouncy Castle braucht keine eigenen Keep-Regeln: JSch (com.jcraft.jsch.bc.*) greift direkt auf die
# benötigten Klassen zu, R8 behält genau diese. Geprüft mit einer echten Verbindung zu OpenSSH 9.6
# (sntrup761, curve25519, Ed25519, ChaCha20-Poly1305 u. a.) mit R8-verkleinertem JSch + Bouncy Castle.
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
