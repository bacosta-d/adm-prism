# ==== 项目自定义 R8 规则（COUI / Compose / Kotlin 的规则由库自带 consumer rules 覆盖）====

# 保留反射/序列化模型示例：
# -keep class com.example.model.** { *; }

# 输出行号信息，便于定位混淆后崩溃
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
