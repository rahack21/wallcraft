# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.wallcraft.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
