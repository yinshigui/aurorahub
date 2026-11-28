# M4/R13：Android Release 混淆骨架（演示定位）
#
# 应用自身类全部保留：KMP + Compose + Koin + kotlinx-serialization 组合下，
# 保守配置优先保证演示包可用；正式上架前应由 Q1 决策后收紧并按崩溃日志回归。
-keep class com.aurorahub.app.** { *; }

# kotlinx-serialization 生成的序列化器不能被重命名
-keep class **$$serializer { *; }
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}

# Compose / Lifecycle 反射入口
-keep class androidx.lifecycle.** { *; }
-keep class androidx.compose.runtime.** { *; }

# 保留注解与行号，便于演示阶段定位崩溃
-keepattributes *Annotation*, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
