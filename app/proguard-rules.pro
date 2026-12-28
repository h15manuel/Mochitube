# El motor de SmartTube lee las respuestas de YouTube con Gson, Retrofit y JsonPath por reflexión: se deja entero.
-keep class com.liskovsoft.** { *; }
-keep class com.eclipsesource.v8.** { *; }
-keep class org.chromium.** { *; }
-keep class retrofit2.** { *; }
-keep class com.google.gson.** { *; }
-keep class com.jayway.jsonpath.** { *; }
-keep class net.minidev.** { *; }
-keep class okhttp3.** { *; }
-keep class org.xbill.DNS.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, Exceptions
-keepclassmembers,allowobfuscation interface * { @retrofit2.http.* <methods>; }
-dontobfuscate
-dontwarn **
# WorkManager (notificaciones) crea su base de datos y sus piezas por reflexión: sin estos constructores la app se cae al abrir.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
