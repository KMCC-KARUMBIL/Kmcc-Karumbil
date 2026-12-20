# KMCC Karumbil release rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
# JavaScript bridge (WebView calls these by name)
-keepclassmembers class com.kmcc.karumbil.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.kmcc.karumbil.MainActivity$* { *; }
# FCM service / WorkManager workers are referenced from the manifest or by class name
-keep class com.kmcc.karumbil.KmccMessagingService { *; }
-keep class * extends androidx.work.ListenableWorker { public <init>(...); }
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlin.**
