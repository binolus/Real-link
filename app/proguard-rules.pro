# Real-link R8 / ProGuard Rules

# Preserve Health Connect SDK records, IPC/AIDL, and reflection-accessed types
-keep class androidx.health.connect.** { *; }
-keep class androidx.health.platform.** { *; }

# Preserve Kotlin coroutines & serialization metadata used by AndroidX
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class kotlin.Metadata { *; }

# Keep Android entry points & services declared in AndroidManifest.xml
-keep class com.watch5.link.MainActivity { *; }
-keep class com.watch5.link.notifications.WatchNotificationService { *; }
-keep class com.watch5.link.service.Watch5KeepAliveService { *; }
