# PixGo ProGuard/R8 Rules

# Hilt
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }
-dontwarn dagger.hilt.**
-dontwarn javax.annotation.**

# Room
-dontwarn androidx.room.paging.**
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.util.FileUtil
-dontwarn androidx.room.util.DBUtil

# FTP Server
-dontwarn org.apache.ftpserver.**
-dontwarn org.apache.mina.**
-dontwarn org.slf4j.impl.StaticLoggerBinder
-dontwarn org.slf4j.impl.StaticMDCBinder

# Compose
-dontwarn androidx.compose.**

# DataStore
-dontwarn androidx.datastore.**

# WorkManager
-dontwarn androidx.work.**

# USB (libaums)
-dontwarn me.jahnen.libaums.**

# Keep model classes used in serialization
-keep class com.pixgo.app.core.file.CameraFile { *; }
-keep class com.pixgo.app.core.transfer.TransferUiState { *; }
-keep class com.pixgo.app.core.connection.FtpTransferStatus { *; }
-keep class com.pixgo.app.core.connection.FtpSessionUiState { *; }
-keep class com.pixgo.app.data.TransferTaskRecord { *; }

# Keep ViewModels for SavedStateHandle
-keepclassmembers public class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Remove verbose/debug/info logs in release.
# 保留 Log.w / Log.e：warning/error 是诊断必需，落盘 LogManager 已独立持久化。
# 剥离 Log.v / Log.d / Log.i：调试细节与业务流不应在 release logcat 输出，
# 落盘 LogManager 仍会按级别持久化 INFO/WARNING/ERROR/CRITICAL。
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
