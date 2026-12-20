# Keep kotlinx.serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.weibotest.app.core.model.**$$serializer { *; }
-keepclassmembers class com.weibotest.app.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.weibotest.app.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.weibotest.app.core.data.CachedFeedSnapshot$$serializer { *; }
-keepclassmembers class com.weibotest.app.core.data.CachedFeedSnapshot {
    *** Companion;
}
-keepclasseswithmembers class com.weibotest.app.core.data.CachedFeedSnapshot {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.weibotest.app.core.data.CachedEmojiMap$$serializer { *; }
-keepclassmembers class com.weibotest.app.core.data.CachedEmojiMap {
    *** Companion;
}
-keepclasseswithmembers class com.weibotest.app.core.data.CachedEmojiMap {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.weibotest.app.core.network.StoredCookie$$serializer { *; }
-keepclassmembers class com.weibotest.app.core.network.StoredCookie {
    *** Companion;
}
-keepclasseswithmembers class com.weibotest.app.core.network.StoredCookie {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.weibotest.app.navigation.**$$serializer { *; }
-keepclassmembers class com.weibotest.app.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.weibotest.app.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}
