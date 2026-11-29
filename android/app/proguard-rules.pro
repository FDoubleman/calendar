# R8 / ProGuard 规则（仅 release 生效）
#
# 结论先行：本项目没有使用 Java/Kotlin 反射、没有 Gson、没有 Room，
# 唯一需要额外保护的是 kotlinx.serialization 生成的序列化器。

# ---------------------------------------------------------------------------
# kotlinx.serialization
#
# @Serializable 类在编译期会生成 `<类名>$$serializer` 和 `Companion`，
# R8 默认会把它们当无用代码删掉（序列化器是"被反射按名字找到"的），
# 结果就是 release 包解析 JSON 时抛 SerializationException。
# 涉及模块：core/festival（节日详情）、core/weather（彩云 / 和风 / etouch）。
# ---------------------------------------------------------------------------
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class app.wannianli.**$$serializer { *; }
-keepclassmembers class app.wannianli.** {
    *** Companion;
}
-keepclasseswithmembers class app.wannianli.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 序列化默认值依赖 @SerialName / @SerialInfo 注解，注解不能被裁掉
-keepattributes RuntimeInvisibleAnnotations

# ---------------------------------------------------------------------------
# okhttp / okio
#
# okhttp 自带 consumer 规则，这里只压掉"可选依赖不存在"的警告。
# ---------------------------------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ---------------------------------------------------------------------------
# 说明：almanac.tsv / festivals.tsv / holidays.tsv / public_festivals.tsv /
# festival_details.json 是通过 `ClassLoader.getResourceAsStream("x.tsv")` 按文件名读取的
# Java 资源（打包在 APK 根目录），不是 res/ 资源，R8 与 shrinkResources 都不会改名或删除，
# 因此无需 keep 规则。
# ---------------------------------------------------------------------------

# 保留行号，release 崩溃日志才能定位到具体行
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
