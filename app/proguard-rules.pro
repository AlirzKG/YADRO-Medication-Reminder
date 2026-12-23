# YADRO release R8 rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Room entities / enums are referenced by generated code
-keep class com.yadro.app.data.db.entity.** { *; }
-keep class com.yadro.app.data.model.** { *; }

# kotlinx.coroutines
-dontwarn kotlinx.coroutines.**
