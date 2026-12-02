package jp.trap.rucq.api

import jp.trap.rucq.support.DateText
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.OffsetDateTime

val JSON = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** 小数秒あり・なしの ISO 8601 を読み、JST の秒精度で書く。 */
object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Instant {
        val s = decoder.decodeString()
        return try {
            OffsetDateTime.parse(s).toInstant()
        } catch (e: Exception) {
            throw SerializationException("bad date $s")
        }
    }

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(DateText.isoJST(value))
}

/** 整数値の Double は Swift の JSONEncoder と同じく `25` の形で書く。 */
fun jsonNumber(n: Double): JsonPrimitive =
    if (n == Math.rint(n) && kotlin.math.abs(n) < 1e15) JsonPrimitive(n.toLong()) else JsonPrimitive(n)
