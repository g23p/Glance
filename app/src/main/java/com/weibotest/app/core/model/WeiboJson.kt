@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.weibotest.app.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

val WeiboJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
    explicitNulls = false
}

/**
 * Tolerant string serializer that accepts JSON strings, numbers, booleans,
 * or `{ "url": "..." }` objects occasionally returned by Weibo endpoints.
 */
object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> element.contentOrNull ?: ""
            is JsonObject -> (element["url"] as? JsonPrimitive)?.contentOrNull ?: ""
            else -> ""
        }
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

/**
 * Tolerant boolean serializer accepting true/false, 1/0, 1.0/0.0, or "1"/"true"/"yes".
 */
object FlexibleBooleanSerializer : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleBoolean", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeBoolean()
        val element = jsonDecoder.decodeJsonElement() as? JsonPrimitive ?: return false
        return if (!element.isString) {
            element.booleanOrNull ?: element.doubleOrNull?.let { it != 0.0 } ?: false
        } else {
            when (element.content.trim().lowercase()) {
                "true", "1", "yes" -> true
                else -> false
            }
        }
    }

    override fun serialize(encoder: Encoder, value: Boolean) {
        encoder.encodeBoolean(value)
    }
}

/**
 * Tolerant Int serializer accepting numeric values, numeric strings, empty strings, or booleans.
 */
object FlexibleIntSerializer : KSerializer<Int> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeInt()
        val element = jsonDecoder.decodeJsonElement() as? JsonPrimitive ?: return 0
        return element.intOrNull
            ?: element.doubleOrNull?.toInt()
            ?: element.content.trim().toIntOrNull()
            ?: if (element.booleanOrNull == true) 1 else 0
    }

    override fun serialize(encoder: Encoder, value: Int) {
        encoder.encodeInt(value)
    }
}

/**
 * Tolerant Long serializer accepting numeric values, numeric strings, or empty strings.
 */
object FlexibleLongSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleLong", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeLong()
        val element = jsonDecoder.decodeJsonElement() as? JsonPrimitive ?: return 0L
        return element.longOrNull
            ?: element.doubleOrNull?.toLong()
            ?: element.content.trim().toLongOrNull()
            ?: 0L
    }

    override fun serialize(encoder: Encoder, value: Long) {
        encoder.encodeLong(value)
    }
}

/**
 * Tolerant Double serializer accepting numeric values, numeric strings, or empty strings.
 */
object FlexibleDoubleSerializer : KSerializer<Double> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleDouble", PrimitiveKind.DOUBLE)

    override fun deserialize(decoder: Decoder): Double {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeDouble()
        val element = jsonDecoder.decodeJsonElement() as? JsonPrimitive ?: return 0.0
        return element.doubleOrNull
            ?: element.content.trim().toDoubleOrNull()
            ?: 0.0
    }

    override fun serialize(encoder: Encoder, value: Double) {
        encoder.encodeDouble(value)
    }
}

/**
 * Tolerant list-of-strings serializer returning emptyList() if Weibo returns null, boolean, or object.
 */
object FlexibleStringListSerializer : KSerializer<List<String>> {
    private val delegate = ListSerializer(String.serializer())
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): List<String> {
        val jsonDecoder = decoder as? JsonDecoder ?: return delegate.deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement() as? JsonArray ?: return emptyList()
        return element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
    }

    override fun serialize(encoder: Encoder, value: List<String>) {
        delegate.serialize(encoder, value)
    }
}

/**
 * Tolerant nullable-object serializer returning null when PHP/Weibo returns `[]` instead of `{}`
 * or when an optional nested card has unexpected fields. Uses JsonElement descriptor to avoid
 * recursive initialization on self-referential DTOs such as StatusDto.
 */
open class TolerantNullableObjectSerializer<T : Any>(
    private val delegateProvider: () -> KSerializer<T>,
) : KSerializer<T?> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): T? {
        val jsonDecoder = decoder as? JsonDecoder
            ?: return decoder.decodeNullableSerializableValue(delegateProvider())
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonObject) return null
        return runCatching { jsonDecoder.json.decodeFromJsonElement(delegateProvider(), element) }
            .getOrNull()
    }

    override fun serialize(encoder: Encoder, value: T?) {
        if (value == null) {
            encoder.encodeNull()
        } else {
            delegateProvider().serialize(encoder, value)
        }
    }
}

/**
 * Tolerant list serializer skipping malformed elements or non-array payloads.
 */
open class TolerantListSerializer<T>(
    private val delegateProvider: () -> KSerializer<T>,
) : KSerializer<List<T>> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): List<T> {
        val jsonDecoder = decoder as? JsonDecoder
            ?: return ListSerializer(delegateProvider()).deserialize(decoder)
        val element = jsonDecoder.decodeJsonElement() as? JsonArray ?: return emptyList()
        val itemSerializer = delegateProvider()
        return element.mapNotNull { item ->
            runCatching { jsonDecoder.json.decodeFromJsonElement(itemSerializer, item) }.getOrNull()
        }
    }

    override fun serialize(encoder: Encoder, value: List<T>) {
        ListSerializer(delegateProvider()).serialize(encoder, value)
    }
}
