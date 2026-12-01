# Xray / gomobile bindings must keep their names for JNI.
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-dontwarn libv2ray.**
-dontwarn go.**

# Font picker lists res/font through reflection (ui/theme/Fonts.kt).
-keep class com.novavpn.app.R$font { public static int *; }
