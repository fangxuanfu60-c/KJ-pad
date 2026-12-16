# KeJiPad ProGuard / R8 混淆保护规则

# 保留核心数据模型与枚举
-keep class com.kejipad.app.model.** { *; }

# 保留导出结构与组件接口
-keep class com.kejipad.app.export.InlineSpan { *; }
-keep class com.kejipad.app.export.MdBlock { *; }
-keep class com.kejipad.app.export.MdBlock$* { *; }
-keep class com.kejipad.app.export.LogicChainItem { *; }
-keep class com.kejipad.app.export.LogicChainStep { *; }

# 保留四大组件与桌面小组件
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.appwidget.AppWidgetProvider

# WebView JS 接口保护
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.kejipad.app.ui.EduWebImportActivity { *; }
-keep class com.kejipad.app.ui.GeoGebraLabActivity { *; }
-keep class com.kejipad.app.ui.GeoGebraLabActivity$* { *; }
-keep class com.kejipad.app.edu.QzEduHtmlParser { *; }

# Sherpa-ONNX (JNI / 原生离线语音与标点恢复)
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**
-dontwarn org.apache.commons.compress.**

# jxl (Excel .xls 解析)
-keep class jxl.** { *; }
-dontwarn jxl.**

# OkHttp3 & Okio
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# org.json
-keep class org.json.** { *; }
-dontwarn org.json.**

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Jsoup HTML parser
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# WorkManager & Workers & Room/Startup reflection
-keep class * extends androidx.work.Worker { <init>(...); }
-keep class * extends androidx.work.CoroutineWorker { <init>(...); }
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.room.RoomDatabase
-keep class androidx.work.impl.** { *; }
-keep class * implements androidx.startup.Initializer { <init>(); }
-keep class com.kejipad.app.work.** { *; }
-dontwarn androidx.work.**

# Data repository & AppWidget
-keep class com.kejipad.app.data.** { *; }
-keep class com.kejipad.app.widget.** { *; }

# Shared protocol & kotlinx.serialization
-keep class com.kejipad.protocol.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class com.kejipad.**$$serializer { *; }
-keepclassmembers class com.kejipad.** {
    *** Companion;
}
-keepclasseswithmembers class com.kejipad.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn kotlinx.serialization.**
