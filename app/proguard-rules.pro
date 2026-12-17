# 「去芜」正式版 R8 / ProGuard 混淆与裁剪保留规则

# 保留异常堆栈中的源文件名与行号，便于本地离线排障日志定位
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# WorkManager 每周快照定时任务由反射实例化，必须完整保留类名与构造函数
-keep class com.phonespace.core.impl.bills.WeeklySnapshotWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Android 四大组件 / DocumentsProvider / FileProvider 保护
-keep class com.phonespace.core.impl.provider.PhoneSpaceDocumentsProvider { *; }
-keep class com.phonespace.core.impl.provider.PublicStorageFileProvider { *; }
-keep class com.phonespace.app.MainActivity { *; }
-keep class com.phonespace.app.ExternalFilePickerActivity { *; }
-keep class com.phonespace.app.SpaceApplication { *; }

# Room 数据库实现、DAO 与实体类保护
-keep class com.phonespace.core.impl.db.** { *; }
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.**

# kotlinx.serialization 注解模型与伴生序列化器保护（空间账单快照 / 本地知识库 JSON）
-keepattributes RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.phonespace.**$$serializer { *; }
-keepclassmembers class com.phonespace.** {
    *** Companion;
}
-keepclasseswithmembers class com.phonespace.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.phonespace.core.impl.knowledge.** { *; }

# 保留契约与公共数据模型，防止跨模块反射/枚举名称被过度裁剪
-keep class com.phonespace.core.contract.** { *; }
-keep class com.phonespace.core.common.** { *; }
